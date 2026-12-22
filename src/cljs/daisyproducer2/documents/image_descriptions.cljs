(ns daisyproducer2.documents.image-descriptions
  (:require [ajax.core :as ajax]
            [daisyproducer2.auth :as auth]
            [daisyproducer2.i18n :refer [tr]]
            [daisyproducer2.notifications :as notifications]
            [fork.re-frame :as fork]
            [re-frame.core :as rf]))

(rf/reg-event-fx
 ::queue-job
 (fn [{:keys [db]} [_ document-id {:keys [values]}]]
   {:db (-> db
            (notifications/set-button-state document-id :describe-images)
            ;; drop the notification of the last start
            (update :errors dissoc :describe-images)
            (update :successes dissoc :describe-images))
    ;; JSON, not transit: a changed <select> gives a string and the API
    ;; only coerces strings to keywords for JSON
    :http-xhrio {:method          :post
                 :format          (ajax/json-request-format)
                 :headers         (auth/auth-header db)
                 :uri             (str "/api/documents/" document-id "/image-descriptions")
                 :params          values
                 :response-format (ajax/json-response-format {:keywords? true})
                 :on-success      [::queue-job-success document-id]
                 :on-failure      [::queue-job-failure document-id]}}))

(rf/reg-event-db
 ::queue-job-success
 (fn [db [_ document-id]]
   (-> db
       (notifications/set-success :describe-images (tr [:image-descriptions/queued]))
       (notifications/clear-button-state document-id :describe-images))))

(rf/reg-event-db
 ::queue-job-failure
 (fn [db [_ document-id {:keys [status] :as response}]]
   (-> db
       (notifications/set-errors :describe-images
                                 (if (= status 409)
                                   (tr [:image-descriptions/pending])
                                   (or (get-in response [:response :status-text])
                                       (get response :status-text))))
       (notifications/clear-button-state document-id :describe-images))))

(defn dropdown
  [{:keys [values handle-change handle-blur disabled?]}
   {:keys [label name options class]}]
  [:div.field.is-horizontal
   {:class class}
   [:div.field-label
    [:label.label label]]
   [:div.field-body
    [:div.field
     [:div.control
      [:div.select
       [:select
        {:name name
         :value (values name "")
         :on-change handle-change
         :on-blur handle-blur
         :disabled (disabled? name)}
        (for [option options]
          ^{:key (ffirst option)}
          [:option
           {:value (ffirst option)}
           (first (vals option))])]]]]]])

(defn textarea
  [{:keys [values handle-change handle-blur disabled?]}
   {:keys [label name placeholder class]}]
  [:div.field.is-horizontal
   {:class class}
   [:div.field-label
    [:label.label {:for name} label]]
   [:div.field-body
    [:div.field
     [:div.control
      [:textarea.textarea
       {:id name
        :name name
        :value (values name "")
        :placeholder placeholder
        :on-change handle-change
        :on-blur handle-blur
        :disabled (disabled? name)}]]]]])

(defn submit-button
  [{:keys [disabled?]}
   {:keys [label name class loading?]}]
  [:div.field.is-horizontal
   {:class class}
   [:div.field-label]
   [:div.field-body
    [:div.field
     [:div.control
      [:button.button.is-primary
       {:type "submit"
        :class (when loading? "is-loading")
        :disabled (disabled? name)}
       [:span.icon {:aria-hidden true} [:i.mi.mi-auto-awesome]]
       [:span label]
       ]]]]])

(defn- job-form [document-id]
  (let [authenticated? @(rf/subscribe [::auth/authenticated?])
        loading? @(rf/subscribe [::notifications/button-loading? document-id :describe-images])]
    [fork/form {:initial-values {:book-type :fiction :audience :child}
                :path [:form :image-descriptions]
                :prevent-default? true
                :clean-on-unmount? true
                :on-submit #(rf/dispatch [::queue-job document-id %])
                :keywordize-keys true}
     (fn [{:keys [form-id handle-submit] :as props}]
       (let [props (assoc props :disabled? (constantly (or (not authenticated?) loading?)))]
         [:form {:id form-id :on-submit handle-submit}
          (dropdown props {:name :book-type :label (tr [:forms/book-type])
                           :options [{:non-fiction (tr [:book-type/non-fiction])}
                                     {:fiction (tr [:book-type/fiction])}]})
          (dropdown props {:name :audience :label (tr [:forms/audience])
                           :options [{:preschool (tr [:audience/preschool])}
                                     {:child (tr [:audience/child])}
                                     {:teen (tr [:audience/teen])}
                                     {:adult (tr [:audience/adult])}]})
          (textarea props {:name :character-descriptions :label (tr [:forms/character-descriptions])
                           :placeholder (tr [:image-descriptions/character-descriptions-placeholder])})
          (submit-button props {:name :submit :label (tr [:describe-images]) :loading? loading?})]))]))

(defn image-descriptions [{:keys [id]}]
  [:<>
   [notifications/success-notification]
   [notifications/error-notification]
   [job-form id]])
