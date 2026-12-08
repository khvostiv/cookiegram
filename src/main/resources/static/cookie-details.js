document.addEventListener("DOMContentLoaded", function () {

    const MIN_QUANTITY = 1;
    const MAX_QUANTITY = 12;
    const MAX_MESSAGE_LENGTH = 40;

    const form = document.getElementById("cookie-details-form");
    const colorInputs = document.querySelectorAll('input[name="icingColor"]');
    const colorOptions = document.querySelectorAll(".details-color-option");
    const messageInput = document.getElementById("cookie-message");
    const messagePreview = document.getElementById("cookie-preview-message");
    const messageCharacterCount = document.getElementById("message-character-count");
    const quantityInput = document.getElementById("cookie-quantity");
    const decreaseButton = document.getElementById("decrease-quantity");
    const increaseButton = document.getElementById("increase-quantity");
    const totalPrice = document.getElementById("cookie-total-price");
    const formError = document.getElementById("details-form-error");
    const cartCount = document.getElementById("details-cart-count");
    const occasionButtons = document.querySelectorAll(".details-occasion-option");
    const occasionLabel = document.getElementById("selected-occasion-label");
    const productHeading = document.querySelector(".details-product-heading h2");
    const productCategory = document.querySelector(".details-product-category");
    const productPrice = document.querySelector(".details-price-card strong");
    const availabilityTitle = document.querySelector(".details-availability strong");
    const availabilityDescription = document.querySelector(".details-availability p");
    const availabilityDot = document.querySelector(".details-availability-dot");
	const submitButton = form.querySelector('button[type="submit"]');

	const storage = sessionStorage;
	const params = new URLSearchParams(window.location.search);
	const requestedProductId = window.cookiegramReorderProductId || params.get("productId");

	let selectedProduct = null;
	let unitPrice = null;
	let selectedOccasion = "General";
    let acceptingOrders = false;
    let loading = false;
    let submitting = false;

    const icingPreviewColors = {
        White: "#ffffff",
        Red: "#d94b5b",
        Blue: "#639bd3",
        Pink: "#e88da8",
        Yellow: "#f1cd50",
        Green: "#78a96d"
    };

    function formatMoney(amount) {
        return "$" + Number(amount).toFixed(2);
    }

    function showError(message) {
        formError.textContent = message;
        formError.hidden = false;
    }

    function clearError() {
        formError.textContent = "";
        formError.hidden = true;
    }

    function canOrder() {
        return selectedProduct !== null &&
            selectedProduct.available === true &&
            acceptingOrders &&
            unitPrice !== null &&
            !loading &&
            !submitting;
    }

    async function loadJson(url) {

        const response = await fetch(url, {
            headers: {
                "Accept": "application/json"
            },
            cache: "no-store"
        });

        if (!response.ok) {
            throw new Error(
                "Unable to verify current product or store information. Please try again."
            );
        }

        return response.json();
    }

    function getSelectedIcing() {

        const selected = document.querySelector(
            'input[name="icingColor"]:checked'
        );

        return selected ? selected.value : "";
    }

    function updateIcingSelection() {

        colorOptions.forEach(function (option) {

            const radio = option.querySelector(
                'input[name="icingColor"]'
            );

            option.classList.toggle(
                "selected",
                Boolean(radio && radio.checked)
            );
        });

        const selectedIcing = getSelectedIcing();

        if (icingPreviewColors[selectedIcing]) {

            messagePreview.style.color =
                icingPreviewColors[selectedIcing];
        }
    }

    colorInputs.forEach(function (input) {

        input.addEventListener("change", function () {

            updateIcingSelection();

            if (canOrder()) {
                clearError();
            }
        });
    });

    function updateMessagePreview() {

        let message = messageInput.value;

        if (message.length > MAX_MESSAGE_LENGTH) {

            message = message.substring(
                0,
                MAX_MESSAGE_LENGTH
            );

            messageInput.value = message;
        }

        messagePreview.textContent =
            message.trim() === ""
                ? "Your Message"
                : message;

        messageCharacterCount.textContent =
            message.length + " / " +
            MAX_MESSAGE_LENGTH + " characters";
    }

    messageInput.addEventListener("input", function () {

        updateMessagePreview();

        if (canOrder()) {
            clearError();
        }
    });

    function getQuantity() {

        let quantity = Number(quantityInput.value);

        if (!Number.isFinite(quantity)) {
            quantity = MIN_QUANTITY;
        }

        quantity = Math.floor(quantity);

        return Math.min(
            MAX_QUANTITY,
            Math.max(MIN_QUANTITY, quantity)
        );
    }

    function updateQuantityDisplay() {

        const quantity = getQuantity();

        quantityInput.value = quantity;

        totalPrice.textContent =
            unitPrice === null
                ? "—"
                : formatMoney(
                    Math.round(unitPrice * 100) *
                    quantity / 100
                );

        decreaseButton.disabled =
            loading ||
            submitting ||
            quantity <= MIN_QUANTITY;

        increaseButton.disabled =
            loading ||
            submitting ||
            quantity >= MAX_QUANTITY;
    }

    increaseButton.addEventListener("click", function () {

        if (
            !loading &&
            !submitting &&
            getQuantity() < MAX_QUANTITY
        ) {

            quantityInput.value = getQuantity() + 1;

            updateQuantityDisplay();
        }
    });

    decreaseButton.addEventListener("click", function () {

        if (
            !loading &&
            !submitting &&
            getQuantity() > MIN_QUANTITY
        ) {

            quantityInput.value = getQuantity() - 1;

            updateQuantityDisplay();
        }
    });

    quantityInput.addEventListener(
        "change",
        updateQuantityDisplay
    );

    function selectOccasion(button) {

        occasionButtons.forEach(function (item) {
            item.classList.remove("selected");
        });

        button.classList.add("selected");

        selectedOccasion =
            button.dataset.occasion || "General";

        if (occasionLabel) {

            occasionLabel.textContent =
                selectedOccasion.toUpperCase();
        }

        if (
            selectedOccasion === "Birthday" &&
            messageInput.value.trim() === ""
        ) {

            messageInput.value = "Happy Birthday!";

            updateMessagePreview();
        }
    }

    occasionButtons.forEach(function (button) {

        button.addEventListener("click", function () {

            selectOccasion(button);

            const personalize =
                document.getElementById("personalize");

            if (personalize) {

                personalize.scrollIntoView({
                    behavior: "smooth",
                    block: "start"
                });
            }
        });
    });

    function restoreSavedSelections() {

        const savedIcing =
            storage.getItem("cookiegramIcing");

        const savedMessage =
            storage.getItem("cookiegramMessage");

        const savedQuantity =
            Number(storage.getItem("cookiegramQuantity"));

        const savedOccasion =
            storage.getItem("cookiegramOccasion");

        if (
            savedIcing &&
            icingPreviewColors[savedIcing]
        ) {

            colorInputs.forEach(function (input) {

                input.checked =
                    input.value === savedIcing;
            });
        }

        if (savedMessage !== null) {

            messageInput.value = savedMessage;
        }

        if (
            Number.isInteger(savedQuantity) &&
            savedQuantity >= MIN_QUANTITY &&
            savedQuantity <= MAX_QUANTITY
        ) {

            quantityInput.value = savedQuantity;
        }

        if (savedOccasion) {

            selectedOccasion = savedOccasion;

            occasionButtons.forEach(function (button) {

                button.classList.toggle(
                    "selected",
                    button.dataset.occasion === savedOccasion
                );
            });

            if (occasionLabel) {

                occasionLabel.textContent =
                    savedOccasion.toUpperCase();
            }
        }

        updateIcingSelection();
        updateMessagePreview();
        updateQuantityDisplay();
    }

    function updateCartCount() {

        const savedQuantity =
            Number(storage.getItem("cookiegramQuantity"));

        if (cartCount) {

            cartCount.textContent =
                Number.isInteger(savedQuantity) &&
                savedQuantity >= MIN_QUANTITY &&
                savedQuantity <= MAX_QUANTITY
                    ? String(savedQuantity)
                    : "0";
        }
    }

    function setAvailability(available, description) {

        submitButton.disabled =
            !available || loading || submitting;

        if (availabilityTitle) {

            availabilityTitle.textContent =
                available
                    ? "AVAILABLE TO ORDER"
                    : "CURRENTLY UNAVAILABLE";
        }

        if (availabilityDescription) {

            availabilityDescription.textContent =
                description;
        }

        if (availabilityDot) {

            availabilityDot.style.backgroundColor =
                available ? "#79a96b" : "#c72f4d";
        }
    }

    function displayProduct(product) {

        const price = Number(product.price);

        if (
            product.price === null ||
            product.price === undefined ||
            !Number.isFinite(price) ||
            price < 0
        ) {

            throw new Error(
                "The product price is currently unavailable."
            );
        }

        selectedProduct = product;
        unitPrice = Math.round(price * 100) / 100;
        window.CookieGramPhoto.show("details-product-photo", product);

        if (productHeading) {

            productHeading.textContent =
                product.name;
        }

        if (productCategory) {

            productCategory.textContent =
                (product.category || "CookieGram")
                    .toUpperCase();
        }

        if (productPrice) {

            productPrice.textContent =
                formatMoney(unitPrice);
        }

        const priceCard =
            document.querySelector(".details-price-card");

        const originalPrice =
            Number(product.originalPrice ?? price);

        if (priceCard) {

            priceCard.querySelectorAll(
                "[data-dynamic-promotion]"
            ).forEach(function (element) {

                element.remove();
            });

            if (
                Number.isFinite(originalPrice) &&
                originalPrice > unitPrice
            ) {

                const originalPriceElement =
                    document.createElement("small");

                originalPriceElement.dataset.dynamicPromotion =
                    "true";

                originalPriceElement.textContent =
                    "Was " + formatMoney(originalPrice);

                originalPriceElement.style.textDecoration =
                    "line-through";

                priceCard.appendChild(
                    originalPriceElement
                );

                if (product.promotionName) {

                    const promotionElement =
                        document.createElement("small");

                    promotionElement.dataset.dynamicPromotion =
                        "true";

                    promotionElement.textContent =
                        product.promotionName;

                    promotionElement.style.color =
                        "#c72f4d";

                    priceCard.appendChild(
                        promotionElement
                    );
                }
            }
        }

        updateQuantityDisplay();
    }

    async function loadProduct(restoreSelections) {

        if (loading) {
            return false;
        }

        loading = true;
        acceptingOrders = false;

        submitButton.disabled = true;

        if (availabilityTitle) {

            availabilityTitle.textContent =
                "CHECKING AVAILABILITY";
        }

        updateQuantityDisplay();

        try {

            const results = await Promise.all([
                loadJson("/customer/api/products"),
                loadJson("/api/business/status")
            ]);

            const products = results[0];
            const businessStatus = results[1];

            if (!Array.isArray(products)) {

                throw new Error(
                    "Product information is unavailable."
                );
            }

            let product;

            const currentProductId =
                selectedProduct
                    ? selectedProduct.id
                    : requestedProductId;

            if (currentProductId) {

                product = products.find(function (item) {

                    return String(item.id) ===
                        String(currentProductId);
                });

            } else {

                product = products.find(function (item) {

                    return String(item.name)
                        .trim()
                        .toLowerCase() ===
                        "chocolate chip cookie pizza";
                });

                if (!product && products.length === 1) {

                    product = products[0];
                }
            }

            if (!product) {

                throw new Error(
                    "This product is unavailable. Please return to Shop and select another product."
                );
            }

            const savedProductId =
                storage.getItem("cookiegramProductId");

            if (
                restoreSelections &&
                (
                    !savedProductId ||
                    String(savedProductId) ===
                        String(product.id)
                )
            ) {

                restoreSavedSelections();
            }

            displayProduct(product);

            acceptingOrders =
                businessStatus.acceptingOrders === true;

            if (!acceptingOrders) {

                const message =
                    businessStatus.message ||
                    "CookieGram is temporarily not accepting new orders.";

                setAvailability(false, message);

                showError(message);

                return false;
            }

            if (product.available !== true) {

                setAvailability(
                    false,
                    "This product is currently unavailable. Please choose another product."
                );

                showError(
                    "This product cannot be ordered at the moment."
                );

                return false;
            }

            clearError();

            setAvailability(
                true,
                businessStatus.currentlyOpen === false
                    ? "Advance orders are available. Choose an available pickup or delivery time during checkout."
                    : "Availability is subject to CookieGram production capacity."
            );

            return true;

        } catch (error) {

            selectedProduct = null;
            unitPrice = null;
            window.CookieGramPhoto.show("details-product-photo", null);
            acceptingOrders = false;

            if (productPrice) {

                productPrice.textContent = "—";
            }

            setAvailability(
                false,
                "Please return to Shop or refresh this page."
            );

            showError(
                error.message ||
                "Unable to load the selected product."
            );

            return false;

        } finally {

            loading = false;

            submitButton.disabled = !canOrder();

            updateQuantityDisplay();
        }
    }

    function validateCustomization() {

        const selectedIcing = getSelectedIcing();
        const message = messageInput.value.trim();

        if (
            !selectedIcing ||
            !icingPreviewColors[selectedIcing]
        ) {

            showError(
                "Please choose an icing color."
            );

            return false;
        }

        if (message === "") {

            showError(
                "Please enter a personalized icing message."
            );

            messageInput.focus();

            return false;
        }

        if (message.length > MAX_MESSAGE_LENGTH) {

            showError(
                "Your icing message must be 40 characters or fewer."
            );

            messageInput.focus();

            return false;
        }

        return true;
    }

    form.addEventListener("submit", async function (event) {

        event.preventDefault();

        if (loading || submitting) {
            return;
        }

        if (!canOrder()) {

            showError(
                "This product or ordering service is currently unavailable."
            );

            return;
        }

        if (!validateCustomization()) {
            return;
        }

        clearError();

        const previousPrice = unitPrice;
        const previousProductName = selectedProduct.name;
        const previousPromotion =
            selectedProduct.promotionName || "";

        submitting = true;

        submitButton.disabled = true;

        try {

            const available = await loadProduct(false);

            if (!available) {
                return;
            }

            if (
                previousPrice !== unitPrice ||
                previousProductName !== selectedProduct.name ||
                previousPromotion !==
                    (selectedProduct.promotionName || "")
            ) {

                showError(
                    "The product price or promotion has changed. Please review the updated details and add your CookieGram to the cart again."
                );

                return;
            }

            if (!validateCustomization()) {
                return;
            }

            const selectedIcing = getSelectedIcing();
            const message = messageInput.value.trim();
            const quantity = getQuantity();

            const originalPrice =
                Number(
                    selectedProduct.originalPrice ??
                    unitPrice
                );

            const productTotal =
                Math.round(unitPrice * 100) *
                quantity / 100;

            const previousProductId =
                storage.getItem("cookiegramProductId");

            if (
                previousProductId &&
                previousProductId !==
                    String(selectedProduct.id)
            ) {

                [
                    "cookiegramIsGift",
                    "cookiegramRecipientName",
                    "cookiegramRecipientPhone",
                    "cookiegramGiftMessage",
                    "cookiegramGiftInstructions",
                    "cookiegramOrderMethod",
                    "cookiegramRequiredDate",
                    "cookiegramRequiredTime",
                    "cookiegramPaymentMethod"
                ].forEach(function (key) {

                    storage.removeItem(key);
                });
            }

            storage.setItem(
                "cookiegramProductId",
                String(selectedProduct.id)
            );

            storage.setItem(
                "cookiegramProductName",
                selectedProduct.name
            );

            storage.setItem(
                "cookiegramProductCategory",
                selectedProduct.category || "CookieGram"
            );

            storage.setItem(
                "cookiegramProductImage",
                selectedProduct.imageUrl ||
                selectedProduct.photoUrl ||
                ""
            );

            storage.setItem(
                "cookiegramProductAltText",
                selectedProduct.altText ||
                selectedProduct.name
            );

            storage.setItem(
                "cookiegramIcing",
                selectedIcing
            );

            storage.setItem(
                "cookiegramMessage",
                message
            );

            storage.setItem(
                "cookiegramQuantity",
                String(quantity)
            );

            storage.setItem(
                "cookiegramOccasion",
                selectedOccasion
            );

            storage.setItem(
                "cookiegramUnitPrice",
                unitPrice.toFixed(2)
            );

            storage.setItem(
                "cookiegramProductTotal",
                productTotal.toFixed(2)
            );

            storage.setItem(
                "cookiegramOriginalUnitPrice",
                (
                    Number.isFinite(originalPrice)
                        ? Math.max(originalPrice, unitPrice)
                        : unitPrice
                ).toFixed(2)
            );

            storage.setItem(
                "cookiegramPromotionName",
                selectedProduct.promotionName || ""
            );

            updateCartCount();

            window.location.href = "/cart";

        } catch (error) {

            showError(
                error.message ||
                "Unable to update your cart. Please try again."
            );

        } finally {

            submitting = false;

            submitButton.disabled = !canOrder();

            updateQuantityDisplay();
        }
    });

    window.addEventListener("pageshow", function (event) {

        if (event.persisted) {

            updateCartCount();

            loadProduct(false);
        }
    });

    updateIcingSelection();
    updateMessagePreview();
    updateQuantityDisplay();
    updateCartCount();

    loadProduct(true);

});