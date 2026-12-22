(ns daisyproducer2.test.image-descriptions-test
  (:require [clojure.string :as str]
            [clojure.test :refer :all]
            [daisyproducer2.documents.image-descriptions :refer :all]))

(def dtbook
  "<?xml version=\"1.0\" encoding=\"UTF-8\"?>
<!DOCTYPE dtbook [
  <!ENTITY nbsp \"&#x00A0;\">
]>
<dtbook xmlns=\"http://www.daisy.org/z3986/2005/dtbook/\" version=\"2005-3\" xml:lang=\"de\">
  <head><meta name=\"dc:Title\" content=\"Das Buch\"/></head>
  <book>
    <bodymatter>
      <level1>
        <h1>Eins</h1>
        <p>p1</p><p>p2</p><p>p3</p><p>p4</p><p>p5 mit<pagenum>7</pagenum> Seitenzahl</p><p>p6</p>
        <prodnote><p>Produktionsnotiz</p></prodnote>
        <p><img src=\"a.jpg\" alt=\"Illustration\"/></p>
        <p>nach a</p>
      </level1>
      <level1>
        <h1>Zwei</h1>
        <imggroup>
          <img src=\"b.jpg\" alt=\"Illustration\"/>
          <caption>Bildlegende</caption>
        </imggroup>
        <p>nach&nbsp;b 1</p><p>nach b 2</p><p>nach b 3</p><p>nach b 4</p>
        <p><img src=\"c.jpg\" alt=\"Vom Verlag\"/></p>
        <!-- <img src=\"d.jpg\" alt=\"Illustration\"/> -->
      </level1>
    </bodymatter>
  </book>
</dtbook>")

(deftest test-images-with-context
  (let [[a b :as images] (extract-images dtbook)]
    (testing "only images with alt=\"Illustration\""
      (is (= ["a.jpg" "b.jpg"] (map :src images))))
    (testing "up to 5 paragraphs before, without page numbers and prodnotes"
      (is (= ["p2" "p3" "p4" "p5 mit Seitenzahl" "p6"] (:before a)))
      (is (empty? (:after a))))
    (testing "topped up to 3 with paragraphs after the image, same level only"
      (is (empty? (:before b)))
      (is (= ["nach b 1" "nach b 2" "nach b 3"] (:after b))))
    (testing "title, heading and caption"
      (is (= ["Das Buch" "Eins" ""] ((juxt :title :heading :caption) a)))
      (is (= ["Zwei" "Bildlegende"] ((juxt :heading :caption) b))))))

(deftest test-clean-description
  (is (= "Lina kniet vor dem Schrank." (clean-description " Lina **kniet**\nvor dem  Schrank. "))))

(deftest test-version-comment
  (is (= "Bildbeschreibungen (literarisch, Kinder 6-9 Jahre, Personenbeschreibungen: ja)"
         (version-comment {:book-type :fiction :audience :child :character-descriptions "Lisa: Mädchen"})))
  (is (= "Bildbeschreibungen (sachlich, Erwachsene, Personenbeschreibungen: nein)"
         (version-comment {:book-type :non-fiction :audience :adult :character-descriptions ""}))))

(deftest test-insert-descriptions
  (let [alt "Ein Bild mit \"Anführungszeichen\" & mehr"
        escaped "Ein Bild mit &quot;Anführungszeichen&quot; &amp; mehr"
        result (insert-descriptions [{:src "a.jpg" :description alt}
                                     {:src "b.jpg"}
                                     {:src "c.jpg" :description "nicht ersetzt"}]
                                    dtbook)]
    (is (str/includes? result (str "<img src=\"a.jpg\" alt=\"" escaped "\"/>")))
    (is (= dtbook (str/replace-first result escaped "Illustration"))
        "apart from that one alt the text is unchanged: DOCTYPE, entities,
        formatting, the commented-out image, b.jpg without a description and
        c.jpg whose alt is not \"Illustration\"")))
