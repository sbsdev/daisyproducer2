(ns daisyproducer2.documents.image-descriptions.async
  "Describe the images of a document in the background and tell the user
  by email when it is done. Refer to
  [[daisyproducer2.documents.image-descriptions]] for the synchronous API."
  (:require [clojure.core.async :as async]
            [clojure.string :as str]
            [clojure.tools.logging :as log]
            [daisyproducer2.config :refer [env]]
            [daisyproducer2.documents.documents :as documents]
            [daisyproducer2.documents.image-descriptions :as describe]
            [daisyproducer2.i18n :refer [tr]]
            [daisyproducer2.mail :as mail]
            [failjure.core :as f]
            [mount.core :refer [defstate]]))

;; The ids of the documents that have a job queued or running. Kept in
;; memory only: a restart loses the queued and running jobs, and the
;; users start them again.
(defonce ^:private pending (atom #{}))

(defn- result-text
  "The part of the mail that says what happened."
  [{:keys [total failed thin version errors] :as result}]
  (let [t #(tr [(keyword "image-descriptions-mail" (name %1))] %2)]
    (cond
      (seq errors) (str/join "\n\n" [(t :invalid [])
                                       (str/join "\n" (map #(str "- " %) errors))
                                       (t :invalid-contact [])])
      (f/failed? result) (t :error [(f/message result)])
      (zero? total) (t :none [])
      (nil? version) (t :all-failed [total])
      :else (str/join "\n\n"
                      (cond-> [(if (zero? failed)
                                 (t :done-all [total version])
                                 (t :done-some [(- total failed) total version]))]
                        (pos? failed) (conj (t :failed [failed]))
                        (pos? thin) (conj (t :thin [thin])))))))

(defn- message [{:keys [document-id book-type audience]} title result]
  (str/join "\n\n"
            [(tr [:image-descriptions-mail/header]
                 [title document-id
                  (tr [(keyword "book-type" (name book-type))])
                  (tr [(keyword "audience" (name audience))])])
             (result-text result)
             (tr [:image-descriptions-mail/link] [(str (env :base-url) "/#/documents/" document-id)])]))

(defn- run-job [{:keys [document-id user] :as job}]
  (let [result (try
                 (describe/describe-document document-id
                                            (select-keys job [:book-type :audience :character-descriptions])
                                            (:uid user))
                 (catch Exception e
                   (log/errorf e "Image descriptions for document %s failed" document-id)
                   (f/fail (str e))))]
    (swap! pending disj document-id)
    (when-let [email (:mail user)]
      (try
        (let [title (:title (documents/get-document document-id))]
          (mail/send-message email
                             (tr [:image-descriptions-mail/subject] [title])
                             (message job title result)))
        (catch Exception e
          (log/errorf e "Could not send the image descriptions mail for document %s" document-id))))))

;; The queued jobs. One worker runs them one after the other, so that the
;; LLM gets one request at a time: the server aborts all requests when it
;; gets more than it can handle.
(defstate job-chan
  ;; NOTE: with 100 queued jobs, queue-job blocks until one is done
  :start (let [queue (async/chan 100)]
           (async/thread
             (loop []
               (when-let [job (async/<!! queue)]
                 ;; run-job catches all exceptions, which would end the loop
                 (run-job job)
                 (recur))))
           queue)
  :stop (when job-chan
          (async/close! job-chan)))

(defn queue-job
  "Queue a job that describes the images of the document with
  `document-id` with the given `options`, see
  [[daisyproducer2.documents.image-descriptions/describe-document]].
  When it is done, `user` gets an email. Return true if the job was
  queued, false if the document already has a job that is queued or
  running."
  [document-id options user]
  (let [[before _] (swap-vals! pending conj document-id)
        queued? (not (contains? before document-id))]
    (when queued?
      (async/>!! job-chan (assoc options :document-id document-id :user user)))
    queued?))
