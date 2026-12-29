(ns daisyproducer2.test.document-sort-test
  (:require [clojure.test :refer [deftest is testing]]
            [daisyproducer2.db.core :as db]
            [daisyproducer2.routes.services :as services]
            [reitit.ring :as ring]
            [ring.mock.request :as mock]))

(deftest document-list-sorting
  (let [app (ring/ring-handler (ring/router [(services/service-routes)]))
        calls (atom [])
        record-query (fn [op] (fn [params] (swap! calls conj [op params]) []))
        request (fn [query]
                  (reset! calls [])
                  (:status (app (mock/request :get "/api/documents" query))))]
    (with-redefs [db/get-documents (record-query :list)
                  db/find-documents (record-query :search)]
      (testing "The default order and pagination do not change"
        (is (= 200 (request {})))
        (is (= [[:list {:limit 100 :offset 0 :order-by "doc.state_id"}]] @calls)))
      (testing "Each column accepts both directions and ties are stable across pages"
        (doseq [[sort order] {"id"           "doc.id"
                              "-id"          "doc.id DESC"
                              "modified_at"  "doc.modified_at, doc.id"
                              "-modified_at" "doc.modified_at DESC, doc.id"
                              "title"        "doc.title, doc.id"
                              "-title"       "doc.title DESC, doc.id"
                              "author"       "doc.author, doc.id"
                              "-author"      "doc.author DESC, doc.id"}]
          (is (= 200 (request {:sort sort :limit 5 :offset 2})))
          (is (= [[:list {:limit 5 :offset 2 :order-by order}]] @calls))))
      (testing "Search and explicit ordering work together"
        (is (= 200 (request {:sort "author,-modified_at,-id" :search "^Ada" :limit 2})))
        (is (= [[:search {:limit 2 :offset 0 :search "Ada%"
                          :order-by "doc.author, doc.modified_at DESC, doc.id DESC"}]]
               @calls)))
      (testing "Malformed sort fields are rejected before any query"
        (doseq [sort ["" "state" "--id" "id," ",author" "id,,title" "title DESC" "title, author"]]
          (is (= 400 (request {:sort sort})) sort)
          (is (empty? @calls)))))))
