(ns mount.core)

;; A simplified defstate for clj-kondo, so that :start and :stop are linted
(defmacro defstate [name & {:keys [start stop]}]
  `(def ~name [~start ~stop]))
