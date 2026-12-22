package io.github.orioneee.internal.utils

/** Saves [text] as a file through the browser's download. */
internal fun downloadTextFile(text: String, filename: String) {
    val parts = newFileParts()
    addFilePart(parts, text)
    downloadFile(parts, filename)
}

internal fun newFileParts(): JsAny = js("[]")

internal fun addFilePart(parts: JsAny, text: String): Unit = js("{ parts.push(new Blob([text])); }")

internal fun downloadFile(parts: JsAny, filename: String): Unit = js(
    """{
    const blob = new Blob(parts, { type: 'application/octet-stream' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
}"""
)

/**
 * Copies [text]. The Clipboard API exists only in secure contexts, and the UI is usually
 * served over plain http from the device: fall back to a selected textarea there.
 */
internal fun copyTextToClipboard(text: String): Unit = js(
    """{
    const fallback = () => {
        const area = document.createElement('textarea');
        area.value = text;
        area.style.position = 'fixed';
        area.style.opacity = '0';
        document.body.appendChild(area);
        area.select();
        try { document.execCommand('copy'); } finally { area.remove(); }
    };
    if (window.isSecureContext && navigator.clipboard) {
        navigator.clipboard.writeText(text).catch(fallback);
    } else {
        fallback();
    }
}"""
)
