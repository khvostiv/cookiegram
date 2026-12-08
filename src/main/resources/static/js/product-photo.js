// Displays a current product photo without changing the personalized icing preview.
window.CookieGramPhoto = {
    show(id, product, fallbackId) {
        const frame = document.getElementById(id);
        if (!frame) return;
        const image = frame.querySelector("img");
        const fallback = fallbackId ? document.getElementById(fallbackId) : null;
        image.onload = null;
        image.onerror = null;
        frame.hidden = true;
        if (fallback) fallback.hidden = false;
        image.removeAttribute("src");
        const value = product && (product.imageUrl || product.photoUrl);
        if (!value) return;
        let url;
        try {
            url = new URL(value, window.location.origin);
            if (!["http:", "https:"].includes(url.protocol)) return;
        } catch {
            return;
        }
        image.alt = product.altText || product.name || "Product photo";
        image.onload = () => {
            frame.hidden = false;
            if (fallback) fallback.hidden = true;
        };
        image.onerror = () => {
            frame.hidden = true;
            if (fallback) fallback.hidden = false;
        };
        image.src = url.href;
    }
};
