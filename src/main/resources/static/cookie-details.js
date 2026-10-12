document.addEventListener("DOMContentLoaded", function () {

    const COOKIE_PRICE = 24.99;
    const MIN_QUANTITY = 1;
    const MAX_QUANTITY = 12;
    const MAX_MESSAGE_LENGTH = 40;

    const form = document.getElementById("cookie-details-form");

    const colorInputs = document.querySelectorAll(
        'input[name="icingColor"]'
    );

    const colorOptions = document.querySelectorAll(
        ".details-color-option"
    );

    const messageInput = document.getElementById(
        "cookie-message"
    );

    const messagePreview = document.getElementById(
        "cookie-preview-message"
    );

    const messageCharacterCount = document.getElementById(
        "message-character-count"
    );

    const quantityInput = document.getElementById(
        "cookie-quantity"
    );

    const decreaseButton = document.getElementById(
        "decrease-quantity"
    );

    const increaseButton = document.getElementById(
        "increase-quantity"
    );

    const totalPrice = document.getElementById(
        "cookie-total-price"
    );

    const formError = document.getElementById(
        "details-form-error"
    );

    const cartCount = document.getElementById(
        "details-cart-count"
    );

    const occasionButtons = document.querySelectorAll(
        ".details-occasion-option"
    );

    const occasionLabel = document.getElementById(
        "selected-occasion-label"
    );


    /* =====================================================
       ICING COLOUR PREVIEW COLOURS
       ===================================================== */

    const icingPreviewColors = {
        White: "#ffffff",
        Red: "#d94b5b",
        Blue: "#639bd3",
        Pink: "#e88da8",
        Yellow: "#f1cd50",
        Green: "#78a96d"
    };


    /* =====================================================
       HELPER - GET SELECTED ICING
       ===================================================== */

    function getSelectedIcing() {

        const selected = document.querySelector(
            'input[name="icingColor"]:checked'
        );

        if (!selected) {
            return "";
        }

        return selected.value;
    }


    /* =====================================================
       ICING COLOUR SELECTION
       ===================================================== */

    function updateIcingSelection() {

        colorOptions.forEach(function (option) {

            option.classList.remove("selected");

            const radio = option.querySelector(
                'input[name="icingColor"]'
            );

            if (radio && radio.checked) {
                option.classList.add("selected");
            }
        });


        const selectedIcing = getSelectedIcing();

        if (
            selectedIcing &&
            icingPreviewColors[selectedIcing]
        ) {

            messagePreview.style.color =
                icingPreviewColors[selectedIcing];
        }


        if (formError) {
            formError.hidden = true;
        }
    }


    colorInputs.forEach(function (input) {

        input.addEventListener("change", function () {

            updateIcingSelection();

        });

    });


    colorOptions.forEach(function (option) {

        option.addEventListener("click", function () {

            const radio = option.querySelector(
                'input[name="icingColor"]'
            );

            if (radio) {

                radio.checked = true;

                radio.dispatchEvent(
                    new Event("change", {
                        bubbles: true
                    })
                );
            }
        });

    });


    /* =====================================================
       PERSONALIZED MESSAGE
       ===================================================== */

    function updateMessagePreview() {

        let message = messageInput.value;

        if (message.length > MAX_MESSAGE_LENGTH) {

            message = message.substring(
                0,
                MAX_MESSAGE_LENGTH
            );

            messageInput.value = message;
        }


        if (message.trim() === "") {

            messagePreview.textContent =
                "Your Message";

        } else {

            messagePreview.textContent =
                message;
        }


        messageCharacterCount.textContent =
            message.length +
            " / " +
            MAX_MESSAGE_LENGTH +
            " characters";


        if (formError) {
            formError.hidden = true;
        }
    }


    messageInput.addEventListener(
        "input",
        updateMessagePreview
    );


    /* =====================================================
       QUANTITY
       ===================================================== */

    function getQuantity() {

        let quantity = Number(
            quantityInput.value
        );

        if (
            !Number.isFinite(quantity) ||
            quantity < MIN_QUANTITY
        ) {

            quantity = MIN_QUANTITY;
        }

        if (quantity > MAX_QUANTITY) {

            quantity = MAX_QUANTITY;
        }

        return quantity;
    }


    function updateQuantityDisplay() {

        const quantity = getQuantity();

        quantityInput.value =
            quantity;

        const total =
            COOKIE_PRICE * quantity;

        totalPrice.textContent =
            "$" + total.toFixed(2);
    }


    increaseButton.addEventListener(
        "click",
        function () {

            let quantity =
                getQuantity();

            if (quantity < MAX_QUANTITY) {

                quantity++;

                quantityInput.value =
                    quantity;

                updateQuantityDisplay();
            }
        }
    );


    decreaseButton.addEventListener(
        "click",
        function () {

            let quantity =
                getQuantity();

            if (quantity > MIN_QUANTITY) {

                quantity--;

                quantityInput.value =
                    quantity;

                updateQuantityDisplay();
            }
        }
    );


    /* =====================================================
       SHOP BY OCCASION BAR
       ===================================================== */

    function selectOccasion(button) {

        occasionButtons.forEach(function (item) {

            item.classList.remove("selected");

        });


        button.classList.add("selected");


        const occasion =
            button.dataset.occasion || "General";


        sessionStorage.setItem(
            "cookiegramOccasion",
            occasion
        );


        if (occasionLabel) {

            occasionLabel.textContent =
                occasion.toUpperCase();
        }


        if (
            occasion === "Birthday" &&
            messageInput.value.trim() === ""
        ) {

            messageInput.value =
                "Happy Birthday!";

            updateMessagePreview();
        }
    }


    occasionButtons.forEach(function (button) {

        button.addEventListener(
            "click",
            function () {

                selectOccasion(button);

                document.getElementById(
                    "personalize"
                ).scrollIntoView({
                    behavior: "smooth",
                    block: "start"
                });

            }
        );

    });


    /* =====================================================
       RESTORE SAVED COOKIE
       ===================================================== */

    function restoreSavedSelections() {

        const savedIcing =
            sessionStorage.getItem(
                "cookiegramIcing"
            );

        const savedMessage =
            sessionStorage.getItem(
                "cookiegramMessage"
            );

        const savedQuantity =
            Number(
                sessionStorage.getItem(
                    "cookiegramQuantity"
                )
            );

        const savedOccasion =
            sessionStorage.getItem(
                "cookiegramOccasion"
            );


        /* ICING */

        if (savedIcing) {

            colorInputs.forEach(function (input) {

                input.checked =
                    input.value === savedIcing;

            });
        }


        /* MESSAGE */

        if (savedMessage !== null) {

            messageInput.value =
                savedMessage;
        }


        /* QUANTITY */

        if (
            savedQuantity >= MIN_QUANTITY &&
            savedQuantity <= MAX_QUANTITY
        ) {

            quantityInput.value =
                savedQuantity;
        }


        /* OCCASION */

        if (savedOccasion) {

            occasionButtons.forEach(
                function (button) {

                    if (
                        button.dataset.occasion ===
                        savedOccasion
                    ) {

                        button.classList.add(
                            "selected"
                        );
                    }
                }
            );


            if (occasionLabel) {

                occasionLabel.textContent =
                    savedOccasion.toUpperCase();
            }
        }


        updateIcingSelection();
        updateMessagePreview();
        updateQuantityDisplay();
    }


    /* =====================================================
       ADD TO CART
       ===================================================== */

    form.addEventListener(
        "submit",
        function (event) {

            event.preventDefault();


            const selectedIcing =
                getSelectedIcing();

            const message =
                messageInput.value.trim();

            const quantity =
                getQuantity();

            const occasion =
                sessionStorage.getItem(
                    "cookiegramOccasion"
                ) || "General";


            /* VALIDATE ICING */

            if (!selectedIcing) {

                formError.textContent =
                    "Please choose an icing color.";

                formError.hidden =
                    false;

                return;
            }


            /* VALIDATE MESSAGE */

            if (message === "") {

                formError.textContent =
                    "Please enter a personalized icing message.";

                formError.hidden =
                    false;

                messageInput.focus();

                return;
            }


            if (
                message.length >
                MAX_MESSAGE_LENGTH
            ) {

                formError.textContent =
                    "Your icing message must be 40 characters or fewer.";

                formError.hidden =
                    false;

                messageInput.focus();

                return;
            }


            formError.hidden =
                true;


            /* SAVE COOKIE */

            sessionStorage.setItem(
                "cookiegramIcing",
                selectedIcing
            );

            sessionStorage.setItem(
                "cookiegramMessage",
                message
            );

            sessionStorage.setItem(
                "cookiegramQuantity",
                String(quantity)
            );

            sessionStorage.setItem(
                "cookiegramOccasion",
                occasion
            );

            sessionStorage.setItem(
                "cookiegramUnitPrice",
                COOKIE_PRICE.toFixed(2)
            );

            sessionStorage.setItem(
                "cookiegramProductTotal",
                (
                    COOKIE_PRICE *
                    quantity
                ).toFixed(2)
            );


            /* UPDATE CART COUNT */

            if (cartCount) {

                cartCount.textContent =
                    quantity;
            }


            /* GO TO CART */

            window.location.href =
                "/cart";
        }
    );


    /* =====================================================
       INITIALIZE PAGE
       ===================================================== */

    restoreSavedSelections();

});