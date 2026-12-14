(ns daisyproducer2.documents.state
  (:require
   [daisyproducer2.ajax :refer [as-transit]]
   [daisyproducer2.auth :as auth]
   [daisyproducer2.i18n :refer [tr]]
   [daisyproducer2.notifications :as notifications]
   [re-frame.core :as rf]))

;; define a bulma tag class for each state, see https://bulma.io/documentation/elements/tag/
(def klass {"open" "is-success" "closed" "is-info"})

(defn state
  "Component to diplay the state in a Bulma tag"
  [state]
  (let [klass (klass state)]
    ;; fall back to the state itself if it has no translation
    [:span.tag {:class klass} (tr [(keyword state) state])]))

(rf/reg-sub
 ::current-state
 :<- [:daisyproducer2.documents.document/current]
 (fn [current] (->> current :state)))

(rf/reg-event-db
  ::set-current-state
  (fn [db [_ state]] (assoc-in db [:current :document :state] state)))

(rf/reg-event-fx
  ::update-state
  (fn [{:keys [db]} [_ document state]]
    {:db (notifications/set-button-state db :document :update)
     :http-xhrio (as-transit
                  {:method          :patch
                   :headers 	     (auth/auth-header db)
                   :uri             (str "/api/documents/" (:id document))
                   :params          {:state state}
                   :on-success      [::ack-update-state state]
                   :on-failure      [::ack-failure]})}))

(rf/reg-event-fx
  ::ack-update-state
  (fn [{:keys [db]} [_ state]]
    {:db (-> db (notifications/clear-button-state :document :update))
     :dispatch [::set-current-state state]}))

(rf/reg-event-db
 ::ack-failure
 (fn [db [_ response]]
   (let [message (or (get-in response [:response :status-text])
                     (get response :status-text))
         errors (get-in response [:response :errors])]
     (-> db
         (notifications/set-errors :document message errors)
         (notifications/clear-button-state :document :update)))))

(defn button
  "Button to change the state of a production"
  [document]
  (let [roles @(rf/subscribe [::auth/user-roles])
        authorized? (auth/intersect? roles #{:admin :review})
        state @(rf/subscribe [::current-state])]
    (if (= state "open")
      [:button.button.is-success
       {:on-click (fn [e] (rf/dispatch [::update-state document "closed"]))
        :disabled (not authorized?)}
       [:span.icon {:aria-hidden true} [:i.mi.mi-verified]]
       [:span (tr [:close])]]
      [:button.button.is-success.is-light
       {:on-click (fn [e] (rf/dispatch [::update-state document "open"]))
        :disabled (not authorized?)}
       [:span.icon {:aria-hidden true} [:i.mi.mi-refresh]]
       [:span (tr [:reopen])]])))
