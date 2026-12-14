(ns daisyproducer2.notifications
  (:require [re-frame.core :as rf]
            [daisyproducer2.i18n :refer [tr]]))

(rf/reg-sub
  ::loading?
  (fn [db [_ id]]
    (-> db :loading id)))

(rf/reg-sub
  ::button-loading?
  (fn [db [_ id which]]
    (-> db :loading :buttons (get id) which)))

(rf/reg-event-db
 ::ack-error
 (fn [db [_ error-id]]
   (update db :errors dissoc error-id)))

(rf/reg-sub
 ::errors
 (fn [db _]
   (-> db :errors)))

(rf/reg-sub
 ::errors?
 :<- [::errors]
 (fn [errors] (seq errors)))

(rf/reg-event-db
 ::ack-success
 (fn [db [_ id]]
   (update db :successes dissoc id)))

(rf/reg-sub
 ::successes
 (fn [db _]
   (-> db :successes)))

(defn set-success [db id message]
  (assoc-in db [:successes id] message))

(defn success-notification []
  (when-let [successes @(rf/subscribe [::successes])]
    [:div.block
     (for [[k message] successes]
       ^{:key k}
       [:div.notification.is-success
        [:button.delete
         {:on-click (fn [_] (rf/dispatch [::ack-success k]))}]
        [:p message]])]))

(defn set-loading [db id]
  (assoc-in db [:loading id] true))

(defn clear-loading [db id]
  (assoc-in db [:loading id] false))

(defn set-button-state [db id which]
  (assoc-in db [:loading :buttons id which] true))

(defn clear-button-state [db id which]
  (update-in db [:loading :buttons id] dissoc which))

(defn loading-spinner []
  [:div.block
   [:p.has-text-centered.has-text-weight-semibold (tr [:loading])]
   [:button.button.is-large.is-fullwidth.is-loading (tr [:loading])]])

(defn set-errors
  ([db id message]
   (set-errors db id message nil))
  ([db id message errors]
   (-> db
       (assoc-in [:errors id :message] message)
       (cond-> (seq errors)
         (assoc-in [:errors id :errors] errors)))))

(defn error-notification []
  (when-let [errors @(rf/subscribe [::errors])]
    [:div.block
     (for [[k v] errors]
       ^{:key k}
       [:div.notification.is-danger
        [:button.delete
         {:on-click (fn [e] (rf/dispatch [::ack-error k]))}]
        [:p [:strong (:message v)]]
        (when (seq (:errors v))
          [:ul
           (for [e (:errors v)]
             ^{:key e}
             [:li (str e)])])])]))
