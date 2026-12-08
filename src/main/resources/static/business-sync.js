document.addEventListener("DOMContentLoaded", async function () {
    const money = value => new Intl.NumberFormat("en-CA", {
        style: "currency",
        currency: "CAD"
    }).format(value);

    async function load(url) {
        const response = await fetch(url, {
            cache: "no-store",
            headers: { "Accept": "application/json" }
        });

        if (!response.ok) {
            throw new Error("Information unavailable");
        }

        return response.json();
    }

    function validText(value) {
        return typeof value === "string" && value.trim() !== "";
    }

    function safeUrl(value) {
        if (!validText(value)) return null;

        try {
            const url = new URL(value, window.location.origin);

            return ["http:", "https:"].includes(url.protocol)
                ? url.href : null;
        } catch {
            return null;
        }
    }

    function addText(parent, tag, value) {
        if (!validText(value)) return;

        const element = document.createElement(tag);
        element.textContent = value;
        parent.appendChild(element);
    }

    function addLink(parent, label, value) {
        const url = safeUrl(value);

        if (!url) return;

        const paragraph = document.createElement("p");
        const link = document.createElement("a");

        link.href = url;
        link.textContent = label;
        link.target = "_blank";
        link.rel = "noopener noreferrer";

        paragraph.appendChild(link);
        parent.appendChild(paragraph);
    }

    function addImage(parent, value, alt) {
        const url = safeUrl(value);

        if (!url) return;

        const image = document.createElement("img");

        image.src = url;
        image.alt = alt || "";
        image.style.maxWidth = "100%";
        image.style.maxHeight = "220px";
        image.style.objectFit = "contain";
        image.loading = "lazy";

        parent.appendChild(image);
    }

    function applyInformation(info) {
        const name = info.businessName || "CookieGram";

        document.querySelectorAll(
            ".cookiegram-logo, .footer-cookiegram-logo, .customer-footer strong"
        ).forEach(element => {
            element.textContent = name;

            if (safeUrl(info.logoUrl)) {
                const image = document.createElement("img");

                image.src = safeUrl(info.logoUrl);
                image.alt = info.logoAlt || name;
                image.style.maxHeight = "48px";
                image.style.maxWidth = "180px";
                image.style.objectFit = "contain";

                image.addEventListener("error", () => {
                    element.textContent = name;
                });

                element.replaceChildren(image);
            }
        });

        document.title = document.body.classList.contains("customer-page")
            ? "My CookieGram | " + name
            : name;

        const footer = document.querySelector(
            ".cookiegram-footer, .customer-footer"
        );

        if (!footer) return;

        const contact = document.createElement("section");

        contact.id = "business-contact-information";
        contact.style.padding = "20px";

        addText(contact, "h3", "Contact " + name);
        addText(contact, "p", info.contactMessage);
        addText(contact, "p", info.address);
        addText(contact, "p", info.phone);
        addText(contact, "p", info.email);

        if (info.supportEmail !== info.email) {
            addText(contact, "p", info.supportEmail);
        }

        if (info.supportPhone !== info.phone) {
            addText(contact, "p", info.supportPhone);
        }

        addText(contact, "p", info.pickupInstructions);

        addLink(contact, "View Location", info.mapUrl);
        addLink(contact, "Instagram", info.instagramUrl);
        addLink(contact, "Facebook", info.facebookUrl);
        addLink(contact, "TikTok", info.tiktokUrl);
        addLink(contact, "Website", info.websiteUrl);
        addLink(contact, "More Social Information", info.otherSocialUrl);

        if (contact.children.length > 1) {
            footer.appendChild(contact);
        }

        const about = document.getElementById("about");

        if (about) {
            const details = document.createElement("section");

            addText(details, "h3", info.aboutHeading || "About Us");
            addText(details, "p", info.tagline);
            addText(details, "p", info.aboutBusiness);
            addText(details, "p", info.businessHistory);

            if (validText(info.establishedYear)) {
                addText(details, "p", "Established " + info.establishedYear);
            }

            addImage(details, info.businessPhotoUrl, info.businessAlt);

            addText(details, "h3", info.ownerName);
            addText(details, "p", info.ownerTitle);
            addText(details, "p", info.ownerIntroduction);

            addImage(details, info.ownerPhotoUrl, info.ownerAlt);

            [
                ["Our Mission", info.mission],
                ["Our Vision", info.vision],
                ["Our Values", info.values]
            ].forEach(([heading, value]) => {
                if (validText(value)) {
                    addText(details, "h3", heading);
                    addText(details, "p", value);
                }
            });

            addText(details, "p", info.customerMessage);

            about.appendChild(details);
        }
    }

    function formatTime(value) {
        if (!value) return "";

        const [hours, minutes] = value.split(":").map(Number);

        return `${hours % 12 || 12}:${String(minutes).padStart(2, "0")} ${hours >= 12 ? "PM" : "AM"}`;
    }

    function applyHours(hours) {
        if (!Array.isArray(hours)) return;

        const openDays = hours.filter(day => !day.closed);

        document.querySelectorAll(
            ".footer-column span, .customer-information-item strong"
        ).forEach(element => {
            if (element.textContent.trim().toUpperCase() === "OPEN 7 DAYS") {
                element.textContent = openDays.length === 7
                    ? "Open 7 Days"
                    : `Open ${openDays.length} Days`;
            }
        });

        document.querySelectorAll(
            ".footer-column span, .customer-information-item p"
        ).forEach(element => {
            if (element.textContent.trim() === "9:00 AM – 6:00 PM") {
                element.replaceChildren();

                hours.forEach(day => {
                    const line = document.createElement("span");

                    const name = day.dayOfWeek.charAt(0) +
                        day.dayOfWeek.slice(1).toLowerCase();

                    line.style.display = "block";

                    line.textContent = day.closed
                        ? `${name}: Closed`
                        : `${name}: ${formatTime(day.openingTime)} – ${formatTime(day.closingTime)}`;

                    element.appendChild(line);
                });
            }
        });
    }

    function applyStatus(status) {
        const notice = document.createElement("div");

        notice.id = "business-status-notice";
        notice.setAttribute("role", "status");
        notice.style.padding = "14px 20px";
        notice.style.textAlign = "center";
        notice.style.fontWeight = "bold";
        notice.style.background = "#eee5d1";
        notice.style.color = "#38284d";

        if (status.acceptingOrders === false) {
            notice.textContent = status.message ||
                "We are temporarily not accepting new orders.";

            document.querySelectorAll(
                'a[href="/cookie-details"]'
            ).forEach(link => {
                link.href = "/products";
                link.textContent = "BROWSE PRODUCTS →";
            });
        } else if (status.currentlyOpen === false) {
            notice.textContent =
                "Outside operating hours. Advance orders are available.";
        } else {
            notice.textContent = "We are accepting orders.";
        }

        const header = document.querySelector(".site-header");

        if (header) {
            header.after(notice);
        }
    }

    function applyFeaturedProduct(products) {
        if (!Array.isArray(products)) return;
        const product = products.find(item =>
            String(item.name).trim().toLowerCase() === "chocolate chip cookie pizza"
        ) || (products.length === 1 ? products[0] : null);
        document.querySelectorAll("[data-featured-price]").forEach(element => {
            const price = product && product.price;
            element.textContent = price != null && Number.isFinite(Number(price))
                ? money(Number(price)) : "See current prices in Shop";
        });
        if (window.CookieGramPhoto) {
            window.CookieGramPhoto.show("home-product-photo", product, "home-cookie-illustration");
            window.CookieGramPhoto.show("customer-product-photo", product, "customer-cookie-illustration");
        }
    }

    function applyDeliveryFee(info) {
        document.querySelectorAll("[data-delivery-fee]").forEach(element => {
            const fee = info.deliveryFee;
            const available = fee != null && Number.isFinite(Number(fee));
            element.textContent = available
                ? (element.hasAttribute("data-fee-only") ? money(Number(fee)) : "GTA delivery — " + money(Number(fee)))
                : "See current delivery fee at checkout";
        });
    }

    const results = await Promise.allSettled([
        load("/api/business/information"),
        load("/api/business/hours"),
        load("/api/business/status"),
        load("/customer/api/products")
    ]);

    if (results[0].status === "fulfilled") {
        applyInformation(results[0].value);
        applyDeliveryFee(results[0].value);
    }

    if (results[1].status === "fulfilled") {
        applyHours(results[1].value);
    }

    applyFeaturedProduct(results[3].status === "fulfilled" ? results[3].value : []);

    if (results[2].status === "fulfilled") {
        applyStatus(results[2].value);
    }
});