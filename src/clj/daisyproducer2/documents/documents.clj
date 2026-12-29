(ns daisyproducer2.documents.documents
  (:require [babashka.fs :as fs]
            [clojure.string :as str]
            [clojure.tools.logging :as log]
            [daisyproducer2.config :refer [env]]
            [daisyproducer2.db.core :as db]
            [daisyproducer2.metrics :as metrics]
            [daisyproducer2.uuid :as uuid]
            [iapetos.collector.fn :as prometheus]))

(def ^:private sort-columns
  {"id"           "doc.id"
   "-id"          "doc.id DESC"
   "modified_at"  "doc.modified_at"
   "-modified_at" "doc.modified_at DESC"
   "title"        "doc.title"
   "-title"       "doc.title DESC"
   "author"       "doc.author"
   "-author"      "doc.author DESC"})

(defn document-order
  "Return only known SQL fragments, or nil for an unsupported sort."
  [sort]
  (if (nil? sort)
    "doc.state_id"
    (let [fields (str/split sort #"," -1)
          columns (mapv sort-columns fields)]
      (when (every? some? columns)
        ;; Break ties across pages without changing the default order.
        (str/join ", " (cond-> columns
                         (not-any? #{"id" "-id"} fields) (conj "doc.id")))))))

(defn get-documents
  [limit offset & [sort]]
  (db/get-documents {:limit limit :offset offset :order-by (document-order sort)}))

(defn find-documents
  [limit offset search & [sort]]
  (db/find-documents {:limit limit :offset offset :search search
                      :order-by (document-order sort)}))

(defn get-document
  [id]
  (db/get-document {:id id}))

(defn get-document-for-product-number
  [product-number]
  (db/get-document-for-product-number {:product-number product-number}))

(defn get-document-for-source-or-title-and-source-edition
  [{:keys [source title source-edition] :as params}]
  (or (and source (not (str/blank? source)) (db/get-document-for-source params))
      (and title source-edition (db/get-document-for-title-and-source-edition params))))

(defn initialize-document
  "Initialize a given `document` by adding a UUIDv7 to it."
  [document]
  (assoc document :identifier (uuid/uuid)))

(defn- document-path [id]
  (let [document-root (env :document-root)
        path (fs/path document-root (str id))
        absolute-path (fs/absolutize path)]
    absolute-path))

(defn insert-document
  [{:keys [id] :as document}]
  (let [path (document-path id)]
    ;; make sure path exists
    (fs/create-dirs (fs/parent path))
    ;; and store the document in the db
    (-> (db/insert-document document)
        db/get-generated-key)))

(defn update-document-meta-data
  [document]
  (db/update-document-meta-data document))

(defn delete-document
  "Delete a document given an `id`. Return the number of rows affected."
  [id]
  (let [path (document-path id)
        deletions (db/delete-document {:id id})]
    ;; remove all versions and images in the file system
    (when-not (fs/delete-tree path)
      ;; if a path does not exist we simply log that fact, but do not
      ;; raise an exception
      (log/errorf "Attempting to delete non-existing document path %s" path))
    deletions))

(prometheus/instrument! metrics/registry #'get-documents)
(prometheus/instrument! metrics/registry #'get-document)
(prometheus/instrument! metrics/registry #'insert-document)
(prometheus/instrument! metrics/registry #'delete-document)
