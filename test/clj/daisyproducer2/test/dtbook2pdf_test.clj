(ns daisyproducer2.test.dtbook2pdf-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [daisyproducer2.documents.preview.dtbook2pdf :as pdf]
            [daisyproducer2.documents.utils :refer [with-tempfile]]))

(deftest trim-large-print-headings
  (with-tempfile [source {:suffix ".xml"}]
    (with-tempfile [target {:suffix ".xml"}]
      (spit (str source)
            (str "<dtbook xmlns=\"http://www.daisy.org/z3986/2005/dtbook/\">"
                 "<book><frontmatter><h2 class=\"implicit\">Hidden</h2></frontmatter>"
                 "<bodymatter><level1><h1> Book </h1><p> Text </p>"
                 "<h2> bla</h2><h3>\tThree  words here \n</h3>"
                 "<h4> <em> Four </em> and <strong>more </strong> </h4>"
                 "<h5><em>Five</em> <em>words</em></h5>"
                 "<h5> &#160;Five&#160; </h5>"
                 "<h6 id=\"six\"> Six </h6></level1></bodymatter></book></dtbook>"))
      (#'pdf/prepare-xml source target)
      (let [result (slurp (str target))]
        (testing "Only whitespace at the edges of h2-h6 is removed"
          (is (str/includes? result "<h2>bla</h2>"))
          (is (str/includes? result "<h3>Three  words here</h3>"))
          (is (str/includes? result "<h4><em>Four </em> and <strong>more</strong></h4>"))
          (is (str/includes? result "<h5><em>Five</em> <em>words</em></h5>"))
          (is (str/includes? result "<h6 id=\"six\">Six</h6>")))
        (is (str/includes? result "<h5>\u00a0Five\u00a0</h5>"))
        (is (not (str/includes? result "Hidden")))
        (testing "Other text is preserved"
          (is (str/includes? result "<h1> Book </h1>"))
          (is (str/includes? result "<p> Text </p>")))))))
