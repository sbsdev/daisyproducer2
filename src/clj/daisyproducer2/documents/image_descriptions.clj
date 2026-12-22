(ns daisyproducer2.documents.image-descriptions
  "Generate image descriptions (alt texts) with a local LLM and store them
  in a new version of the document."
  (:require [babashka.fs :as fs]
            [cheshire.core :as json]
            [clj-http.client :as client]
            [clojure.data.xml :as xml]
            [clojure.data.zip.xml :refer [text xml->]]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.tools.logging :as log]
            [clojure.zip :as zip]
            [daisyproducer2.config :refer [env]]
            [daisyproducer2.documents.utils :refer [with-tempfile]]
            [daisyproducer2.documents.versions :as versions]
            [daisyproducer2.i18n :refer [tr]]
            [daisyproducer2.metrics :as metrics]
            [failjure.core :as f]
            [iapetos.collector.fn :as prometheus]
            [sigel.xslt.core :as xslt])
  (:import (java.util Base64)))

(def global-prompt
  {:non-fiction (slurp (io/resource "prompts/non-fiction.md"))
   :fiction (slurp (io/resource "prompts/fiction.md"))})

;; Appended to every prompt. It is not part of the prompts because it is
;; about the format of the answer, not about its content.
(def ^:private global-closing
  (str "Gib jetzt ausschliesslich den fertigen Alternativtext aus, als einfachen "
       "Text ohne Markdown, ohne Überschrift oder Einleitung wie »Alternativtext:« "
       "und ohne Anführungszeichen um den ganzen Text."))

(defn version-comment
  "The comment of the new version. It contains the `options`, so that the
  users can see later what they chose."
  [{:keys [book-type audience character-descriptions]}]
  (format "Bildbeschreibungen (%s, %s, Personenbeschreibungen: %s)"
          (str/lower-case (tr [(keyword "book-type" (name book-type))]))
          (tr [(keyword "audience" (name audience))])
          (if (str/blank? character-descriptions) "nein" "ja")))

;;; Context

(def ^:private max-context-chars 4000)

(defn- fits? [[before after]]
  (let [total-chars (reduce + (map count (concat before after)))]
    (or (<= total-chars max-context-chars)
        (<= (+ (count before) (count after)) 1))))

(defn- shorten [[before after]]
  (if (seq before) [(subvec before 1) after] [before (pop after)]))

(defn- cap-context
  "Drop the paragraphs furthest from the image until `before` and `after`
  fit into `max-context-chars`. Always keep at least one paragraph."
  [before after]
  (first (filter fits? (iterate shorten [(vec before) (vec after)]))))

(defn extract-images
  "Return the images of the DTBook `source` (a file or an XML string) that
  need a description, i.e. that have alt=\"Illustration\", together with
  their context."
  [source]
  (let [xslt [(xslt/compile-xslt (io/resource "xslt/filterBrlContractionhints.xsl"))
              (xslt/compile-xslt (io/resource "xslt/imageContext.xsl"))]
        root (-> (xslt/transform xslt source) str xml/parse-str zip/xml-zip)]
    (for [image (xml-> root :image)
          :let [[before after] (cap-context (xml-> image :before :p text)
                                            (xml-> image :after :p text))]]
      (assoc (:attrs (zip/node image)) :before before :after after))))

(def target-audience {:preschool "Kinder bis 6 Jahre"
                      :child "Kinder 6-9 Jahre"
                      :teen "Kinder und Jugendliche ab 10 Jahren"
                      :adult "Erwachsene"})

(defn image-context
  "The context of an `image` as it is sent to the LLM."
  [{:keys [title heading caption before after]} {:keys [audience character-descriptions]}]
  (->>
   (for [[label value] [["Buchtitel: " title]
                        ["Kapitelüberschrift: " heading]
                        ["Zielgruppe: " (target-audience audience)]
                        ["Bildunterschrift: " caption]
                        ["Personenbeschreibungen:\n" character-descriptions]
                        ["Umgebender Text vor dem Bild:\n" (str/join "\n" before)]
                        ["Umgebender Text nach dem Bild:\n" (str/join "\n" after)]
                        ["Umgebender Text: " (when (and (empty? before) (empty? after)) "kein umgebender Text")]]
         :when (seq value)]
     (str label value))
   (str/join "\n")))

;;; LLM

(def ^:private mime-types
  {"jpg" "image/jpeg" "jpeg" "image/jpeg" "png" "image/png" "gif" "image/gif"})

(defn- encode-file [file]
  (let [mime-type (or (mime-types (str/lower-case (fs/extension file)))
                      (throw (ex-info (str "Unsupported image type " file) {})))]
    (str "data:" mime-type ";base64,"
         (.encodeToString (Base64/getEncoder) (fs/read-all-bytes file)))))

(defn- prompt
  [image {:keys [book-type] :as options}]
  (format "%s\n\nKontext: %s\n\n%s"
          (global-prompt book-type) (image-context image options) global-closing))

(defn- query
  "Send `prompt` and the image `file` to the LLM and return the HTTP
  response."
  [prompt file]
  (let [{:keys [url model timeout-ms max-tokens]} (env :image-descriptions)]
    (client/post
     (str url "/chat/completions")
     {:content-type :json
      :as :json
      :socket-timeout timeout-ms
      :connection-timeout 10000
      :body (json/generate-string
             {:model model
              :max_tokens max-tokens
              :messages [{:role "user"
                          :content [{:type "text" :text prompt}
                                    {:type "image_url" :image_url {:url (encode-file file)}}]}]})})))

(defn clean-description
  [description]
  (-> description
      (str/replace #"\*\*|__" "")
      (str/replace #"\s+" " ")
      str/trim))

(defn get-description
  "Return `image` with a `:description`, or unchanged if the LLM did not
  give one. Log why."
  [image image-dir {:keys [book-type audience] :as options}]
  (let [{:keys [src]} image]
    (log/infof "%s: type %s, audience %s" src book-type audience)
    (try
      (let [response (query (prompt image options) (fs/file image-dir src))
            {{:keys [choices usage model timings]} :body} response
            {{:keys [content reasoning_content]} :message finish-reason :finish_reason} (first choices)
            description (clean-description (or content ""))]
        ;; timings are llama-server's own: processing time without network and queueing
        (log/infof "%s: %s, model %s, %.0fs, %s prompt and %s completion tokens (%.0f tokens/s), %d chars reasoning: %s"
                   src finish-reason model (/ (+ (:prompt_ms timings 0) (:predicted_ms timings 0)) 1000.0)
                   (:prompt_tokens usage) (:completion_tokens usage) (:predicted_per_second timings 0.0)
                   (count reasoning_content) content)
        (cond
          (= finish-reason "length")
          (do (log/warnf "%s: no description, the model ran out of tokens (max-tokens %s) before it answered"
                         src (:max-tokens (env :image-descriptions)))
              image)
          (str/blank? description)
          (do (log/warnf "%s: no description, the answer was empty (finish reason %s)" src finish-reason)
              image)
          :else (assoc image :description description)))
      ;; one failed request (timeout, HTTP 500) must not end the whole
      ;; document: the image just gets no description
      (catch Exception e
        ;; clj-http puts the response of an error status into the ex-data
        (let [{:keys [status body]} (ex-data e)]
          (if (= status 503)
            (log/warnf "%s: no description, LLM not ready: %s" src body)
            (log/warnf e "%s: no description, %s %s" src (ex-message e) body)))
        image))))

;;; Insert the descriptions

(defn- escape-xml
  "Escape `s` for XML 1.0, like commons-text's StringEscapeUtils/escapeXml10:
  remove the characters XML 1.0 does not allow (control characters, U+FFFE,
  U+FFFF and unpaired surrogates), escape the five markup characters and
  write the discouraged control characters U+007F–U+0084 and U+0086–U+009F
  as character references."
  [s]
  (-> s
      (str/replace #"[\x00-\x08\x0B\x0C\x0E-\x1F\uFFFE\uFFFF]|\p{Cs}" "")
      (str/escape {\& "&amp;" \< "&lt;" \> "&gt;" \" "&quot;" \' "&apos;"})
      (str/replace #"[\x7F-\x84\x86-\x9F]" #(str "&#" (int (first %)) ";"))))

(defn insert-descriptions
  "Return the DTBook text `xml` with the alt of every img that has an
  `:description` in `images` and whose alt is still
  \"Illustration\" set to that text. This works on the text, not on
  parsed XML, so everything else stays exactly as it was: DOCTYPE,
  entity references and formatting."
  [images xml]
  (let [descriptions (into {} (comp (filter :description) (map (juxt :src :description))) images)]
    (str/replace
     xml #"<img\s[^>]*>"
     (fn [tag]
       (if-let [description (descriptions (second (re-find #"\ssrc=\"([^\"]*)\"" tag)))]
         ;; a function, not a string: a $ in the alt would be read as a group reference
         (str/replace-first tag #"\salt=\"\s*Illustration\s*\""
                            (fn [_] (str " alt=\"" (escape-xml description) "\"")))
         tag)))))

;;; The whole document

(defn describe-document
  "Describe all images of the document with `document-id` that still have
  alt=\"Illustration\". The `options` are the `:book-type` (:non-fiction
  or :fiction), the `:audience` and, optionally, the
  `:character-descriptions`, a text that describes the people in the
  book. Store the result as a new version created by `user`.
  Return a map with the number of images (`:total`, `:failed`) and
  the id of the new `:version`, if one was created. Return a failure
  if the new version does not validate.

  The images are described one after the other, with one request to the
  LLM at a time."
  [document-id options user]
  (let [image-dir (fs/path (env :document-root) (str document-id) "images")
        images (extract-images (versions/get-content (versions/get-latest document-id)))
        described-images (mapv #(get-description % image-dir options) images)
        summary {:total (count images)
                 :failed (count (remove :description described-images))}]
    (log/infof "Document %s: %s" document-id summary)
    (if (not-any? :description described-images)
      summary
      (with-tempfile [tempfile {:prefix "daisyproducer-" :suffix ".xml"}]
        ;; Use the latest version again: someone may have uploaded a new one
        ;; in the meantime. Only images that still have alt="Illustration"
        ;; get a description, so this never overwrites newer work.
        (->> document-id
             versions/get-latest
             versions/get-content
             slurp
             (insert-descriptions described-images)
             (spit (fs/file tempfile)))
        (let [version (versions/insert-version document-id (fs/file tempfile) (version-comment options) user)]
          (if (f/failed? version)
            version
            (assoc summary :version version)))))))

(prometheus/instrument! metrics/registry #'describe-document)
