document.addEventListener("DOMContentLoaded", async function () {
    const panel = document.querySelector(".details-cookie-panel");
    const preview = document.querySelector(".details-cookie");

    if (!panel || !preview) {
        return;
    }

    try {
        const response = await fetch("/customer/api/products", {
            headers: {
                "Accept": "application/json"
            },
            cache: "no-store"
        });

        if (!response.ok) {
            return;
        }

        const products = await response.json();

        if (!Array.isArray(products)) {
            return;
        }

        const params = new URLSearchParams(window.location.search);

        const productId =
            window.cookiegramReorderProductId ||
            params.get("productId");

        let product;

        if (productId) {
            product = products.find(function (item) {
                return String(item.id) === String(productId);
            });
        } else {
            product = products.find(function (item) {
                return String(item.name).trim().toLowerCase() ===
                    "chocolate chip cookie pizza";
            });

            if (!product && products.length === 1) {
                product = products[0];
            }
        }

        if (!product || !product.imageUrl) {
            return;
        }

        const imageUrl = new URL(
            product.imageUrl,
            window.location.origin
        );

        if (!["http:", "https:"].includes(imageUrl.protocol)) {
            return;
        }

        const container = document.createElement("div");

        container.style.width = "100%";
        container.style.maxWidth = "390px";
        container.style.marginBottom = "30px";

        const image = document.createElement("img");

        image.alt = product.name;
        image.style.display = "block";
        image.style.width = "100%";
        image.style.maxHeight = "320px";
        image.style.objectFit = "contain";
        image.style.borderRadius = "12px";

        image.addEventListener("load", function () {
            container.appendChild(image);
            panel.insertBefore(container, preview);
        }, { once: true });

        image.src = imageUrl.href;

    } catch (error) {
        console.warn("Product photo could not be loaded.");
    }
});