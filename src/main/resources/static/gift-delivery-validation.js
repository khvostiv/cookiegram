document.addEventListener("DOMContentLoaded", function () {
    const form = document.getElementById("pickup-delivery-form");
    const delivery = document.getElementById("delivery-option");
    const pickup = document.getElementById("pickup-option");

    if (!form || !delivery || !pickup) {
        return;
    }

    const section = document.createElement("div");

    section.className = "pickup-delivery-date-area";
    section.style.margin = "18px 0";
    section.hidden = true;

    section.innerHTML = `
        <label for="gift-delivery-phone">
            RECIPIENT PHONE NUMBER *
        </label>
        <input type="tel"
               id="gift-delivery-phone"
               maxlength="14"
               inputmode="tel"
               placeholder="Enter recipient's phone number"
               style="width:100%;box-sizing:border-box;padding:16px;border:2px solid #e0cfc6;border-radius:8px;background:#ffffff;color:#4a2c25;">
        <small>Required when delivering a gift.</small>
        <p id="gift-delivery-phone-error"
           role="alert"
           style="color:#c72f4d;"
           hidden></p>
    `;

    const actions = form.querySelector(".pickup-delivery-actions");

    form.insertBefore(section, actions);

    const phone = document.getElementById("gift-delivery-phone");
    const error = document.getElementById("gift-delivery-phone-error");

    phone.value =
        sessionStorage.getItem("cookiegramRecipientPhone") || "";

    function requiresPhone() {
        return sessionStorage.getItem("cookiegramIsGift") === "true" &&
               delivery.checked &&
               !delivery.disabled;
    }

    function updateField() {
        const required = requiresPhone();

        section.hidden = !required;
        section.style.display = required ? "block" : "none";

        phone.required = required;
        phone.disabled = !required;

        if (!required) {
            error.hidden = true;
        }
    }

    function validatePhone() {
        if (!requiresPhone()) {
            return true;
        }

        const value = phone.value.trim();
        const digits = value.replace(/\D/g, "");

        if (!/^[0-9()\s.-]+$/.test(value) ||
            digits.length !== 10) {

            error.textContent =
                "Please enter a valid 10-digit recipient phone number.";

            error.hidden = false;
            phone.focus();

            return false;
        }

        sessionStorage.setItem(
            "cookiegramRecipientPhone",
            digits
        );

        error.hidden = true;

        return true;
    }

    phone.addEventListener("input", function () {
        sessionStorage.setItem(
            "cookiegramRecipientPhone",
            phone.value.trim()
        );

        error.hidden = true;
    });

    pickup.addEventListener("change", updateField);
    delivery.addEventListener("change", updateField);

    form.addEventListener("submit", function (event) {
        if (!validatePhone()) {
            event.preventDefault();
            event.stopImmediatePropagation();
        }
    }, true);

    const observer = new MutationObserver(updateField);

    observer.observe(delivery, {
        attributes: true,
        attributeFilter: ["disabled"]
    });

    const timer = setInterval(updateField, 500);

    window.addEventListener("pagehide", function () {
        clearInterval(timer);
    });

    window.addEventListener("pageshow", updateField);

    updateField();
});