package com.Lia.assistant.forge

object ForgeHtml {
    private val FENCE_START = Regex("^\\s*```(?:html|HTML)?\\s*\\n?")
    private val FENCE_END = Regex("\\n?\\s*```\\s*$")
    private const val SAFETY_NET_MARKER = "data-lia-safety-net=\"1\""

    fun stripFences(raw: String): String {
        var s = raw.trim()
        s = s.replace(FENCE_START, "")
        s = s.replace(FENCE_END, "")
        val docIdx = s.indexOf("<!DOCTYPE", ignoreCase = true)
        val htmlIdx = s.indexOf("<html", ignoreCase = true)
        val startIdx = listOf(docIdx, htmlIdx).filter { it >= 0 }.minOrNull()
        if (startIdx != null && startIdx > 0) {
            s = s.substring(startIdx)
        }
        return s.trim()
    }

    fun looksLikeHtml(raw: String): Boolean {
        val lower = raw.lowercase()
        return lower.contains("<!doctype html") ||
            (lower.contains("<html") && lower.contains("<body")) ||
            (lower.contains("<section") && lower.contains("<div"))
    }

    fun isComplete(html: String): Boolean = html.contains("</html>", ignoreCase = true)

    fun repairTruncated(raw: String): String {
        var s = raw.trimEnd()
        val lower = s.lowercase()
        val openScripts = "<script".toRegex().findAll(lower).count()
        val closeScripts = "</script>".toRegex().findAll(lower).count()
        val openStyles = "<style".toRegex().findAll(lower).count()
        val closeStyles = "</style>".toRegex().findAll(lower).count()
        val sb = StringBuilder(s)
        if (openStyles > closeStyles) sb.append("\n</style>")
        if (openScripts > closeScripts) sb.append("\n</script>")
        if (!lower.contains("</body>")) sb.append("\n</body>")
        if (!lower.contains("</html>")) sb.append("\n</html>")
        return sb.toString()
    }

    fun withSafetyNet(html: String): String {
        if (html.contains(SAFETY_NET_MARKER)) return html
        val snippet = """
<script $SAFETY_NET_MARKER>
(function(){
  setTimeout(function(){
    var els = document.querySelectorAll('section, main, header, footer, article, div, h1, h2, h3, p, a, button');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!el || el.getAttribute('aria-hidden') === 'true') continue;
      if (el.tagName === 'CANVAS') continue;
      var st = window.getComputedStyle(el);
      if (st.position === 'fixed' || st.pointerEvents === 'none') continue;
      if (parseFloat(st.opacity) < 0.05) {
        var r = el.getBoundingClientRect();
        if (r.top < window.innerHeight * 1.15 && r.bottom > -40) {
          el.style.transition = 'opacity 420ms ease, transform 420ms ease';
          el.style.opacity = '1';
          if (st.transform && st.transform !== 'none') el.style.transform = 'none';
        }
      }
    }
  }, 1400);
})();
</script>
""".trimIndent()
        val closeBody = html.lastIndexOf("</body>", ignoreCase = true)
        return if (closeBody >= 0) {
            html.substring(0, closeBody) + "\n" + snippet + "\n" + html.substring(closeBody)
        } else {
            html + "\n" + snippet
        }
    }
}
