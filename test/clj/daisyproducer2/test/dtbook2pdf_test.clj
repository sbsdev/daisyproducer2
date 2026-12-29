(ns daisyproducer2.test.dtbook2pdf-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [daisyproducer2.documents.preview.dtbook2pdf :as pdf]
            [daisyproducer2.documents.utils :refer [with-tempfile]]))

(deftest bridgehead-footnotes
  (with-tempfile [input {:suffix ".xml"}]
    (with-tempfile [output {:suffix ".xml"}]
      (spit (.toFile input)
            "<dtbook xmlns=\"http://www.daisy.org/z3986/2005/dtbook/\" version=\"2005-3\">
               <book><bodymatter><level1><h1>Kapitel<noteref idref=\"#heading\"/></h1>
                 <bridgehead>Hier der Titel<noteref idref=\"#fn\"/></bridgehead>
                 <p>Hier der Text.<noteref idref=\"#body\"/></p>
                 <note id=\"fn\">
                   <p>Hier hockt die Fussnote.</p>
                 </note>
                 <bridgehead><em>Mehr<noteref idref=\"#multi\"/></em></bridgehead>
                 <note id=\"multi\"><p>Mit <strong>Nachdruck</strong>.</p><p id=\"part2\">Zweiter Absatz.</p></note>
                 <bridgehead>Anmerkung<noteref idref=\"#comment\"/></bridgehead>
                 <note id=\"comment\"><p>Text.</p><!-- end --></note>
                 <note id=\"body\"><p>Eins.</p><p>Zwei.</p></note>
                 <note id=\"heading\"><p>Drei.</p><p>Vier.</p></note>
               </level1></bodymatter></book>
             </dtbook>")
      (#'pdf/prepare-xml input output)
      (let [xml (slurp (.toFile output))]
        (testing "neither indentation nor a comment follows the last paragraph"
          (is (str/includes? xml "<note id=\"fn\"><p>Hier hockt die Fussnote.</p></note>"))
          (is (str/includes? xml "<note id=\"comment\"><p>Text.<!-- end --></p></note>")))
        (testing "a line break separates paragraphs without losing markup or IDs"
          (is (str/includes? xml (str "<note id=\"multi\"><p>Mit <strong>Nachdruck</strong>.<br/>"
                                      "<span id=\"part2\">Zweiter Absatz.</span></p></note>"))))
        (testing "the title, references and ordinary footnotes stay intact"
          (is (str/includes? xml "<bridgehead>Hier der Titel<noteref idref=\"#fn\"/></bridgehead>"))
          (is (str/includes? xml "<p>Hier der Text.<noteref idref=\"#body\"/></p>"))
          (is (str/includes? xml "<note id=\"heading\"><p>Drei.</p><p>Vier.</p></note>"))
          (is (str/includes? xml "<note id=\"body\"><p>Eins.</p><p>Zwei.</p></note>")))))))
