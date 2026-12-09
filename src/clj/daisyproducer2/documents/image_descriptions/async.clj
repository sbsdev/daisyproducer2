(ns daisyproducer2.documents.image-descriptions.async
  "Describe the images of a document in the background, as a job whose
  progress can be queried. Refer to
  [[daisyproducer2.documents.image-descriptions]] for the synchronous API."
  (:require [clojure.core.async :as async]
            [clojure.tools.logging :as log]
            [daisyproducer2.documents.image-descriptions :as describe]
            [failjure.core :as f]
            [mount.core :refer [defstate]]))

;; The job of each document, by document id: {:state :queued}, then
;; {:state :running, :done, :total} while it runs, then the result of
;; describe-document with :state :done, or {:state :failed, :error}. Kept
;; in memory only: a restart loses queued and running jobs, and the users
;; start them again.
(defonce ^:private jobs (atom {}))

(defn job
  "The job of the document with `document-id`, if there is one."
  [document-id]
  (@jobs document-id))

(defn- run-job [{:keys [document-id book-type audience user]}]
  (swap! jobs assoc document-id {:state :running :done 0 :total 0})
  (let [progress #(swap! jobs update document-id assoc :done %1 :total %2)
        result (try
                 (describe/describe-document document-id book-type audience user :progress progress)
                 (catch Exception e
                   (log/errorf e "Image descriptions for document %s failed" document-id)
                   (f/fail (str e))))]
    (swap! jobs update document-id merge
           (if (f/failed? result)
             {:state :failed :error (f/message result) :errors (:errors result)}
             (assoc result :state :done)))))

;; The queued jobs. One worker runs them one after the other, so that the
;; LLM gets one request at a time: the server aborts all requests when it
;; gets more than it can handle.
(defstate job-queue
  ;; NOTE: with 100 queued jobs, queue-job blocks until one is done
  :start (let [queue (async/chan 100)]
           (async/thread
             (loop []
               (when-let [job (async/<!! queue)]
                 ;; run-job catches all exceptions, which would end the loop
                 (run-job job)
                 (recur))))
           queue)
  :stop (when job-queue
          (async/close! job-queue)))

(defn queue-job
  "Queue a job that describes the images of the document with
  `document-id`, see [[daisyproducer2.documents.image-descriptions/describe-document]].
  Return true if the job was queued, false if the document already has a
  job that is queued or running."
  [document-id book-type audience user]
  (let [active? #(#{:queued :running} (get-in % [document-id :state]))
        [before after] (swap-vals! jobs #(if (active? %) % (assoc % document-id {:state :queued})))
        queued? (not= before after)]
    (when queued?
      (async/>!! job-queue {:document-id document-id :book-type book-type
                            :audience audience :user user}))
    queued?))
