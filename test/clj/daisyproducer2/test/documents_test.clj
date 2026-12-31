(ns daisyproducer2.test.documents-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [daisyproducer2.config :refer [env]]
            [daisyproducer2.db.core :as db]
            [daisyproducer2.documents.documents :as documents]
            [daisyproducer2.documents.utils :refer [with-tempdir]]))

(deftest delete-document-local-tables
  (with-tempdir [root {}]
    (let [tables (fs/create-dirs (fs/path root "tables"))
          document-path (fs/create-dirs (fs/path root "42"))
          document (atom {:identifier "book"})
          local ["sbs-de-g1-white-book.mod" "sbs-de-g2-white-book.mod"
                 "sbs-de-g2-name-white-book.mod" "sbs-de-g2-place-white-book.mod"]
          other ["sbs-de-g1-white.mod" "sbs-de-g2-white-book2.mod"]]
      (doseq [filename (concat local other)]
        (fs/create-file (fs/path tables filename)))
      (with-redefs [env {:document-root (str root) :tables-dir (str tables)}
                    db/get-document (fn [{:keys [id]}] (when (= 42 id) @document))
                    db/delete-document (fn [_] (reset! document nil) 1)]
        (is (= 1 (documents/delete-document 42)))
        (is (not (fs/exists? document-path)))
        (is (= (set other) (set (map fs/file-name (fs/list-dir tables)))))))))

(deftest delete-document-with-missing-tables
  (with-tempdir [root {}]
    (let [local (fs/create-file (fs/path root "sbs-de-g2-place-white-book.mod"))
          global (fs/create-file (fs/path root "sbs-de-g2-place-white.mod"))]
      (with-redefs [env {:document-root (str root) :tables-dir (str root)}
                    db/get-document (constantly {:identifier "book"})
                    db/delete-document (constantly 1)]
        (testing "no row deleted"
          (fs/create-dirs (fs/path root "42"))
          (with-redefs [db/delete-document (constantly 0)]
            (is (zero? (documents/delete-document 42)))
            (is (fs/exists? local))))
        (testing "no identifier must not select global tables"
          (fs/create-dirs (fs/path root "42"))
          (with-redefs [db/get-document (constantly nil)]
            (is (= 1 (documents/delete-document 42)))
            (is (fs/exists? global))))
        (testing "only one table exists"
          (fs/create-dirs (fs/path root "42"))
          (is (= 1 (documents/delete-document 42)))
          (is (not (fs/exists? local))))))))
