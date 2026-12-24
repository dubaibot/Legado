(function () {
  var esc = function (s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c];
    });
  };
  var entries = [];
  function applyTheme(t) {
    if (!t) return;
    var root = document.documentElement.style;
    root.setProperty("--hp-surface", t.surfaceVariant || "#eee");
    root.setProperty("--hp-text", t.onSurface || "#111");
    root.setProperty("--hp-muted", t.onSurfaceVariant || "#666");
    root.setProperty("--hp-primary", t.primary || "#6750a4");
  }
  function render(ctx) {
    applyTheme(ctx.theme || {});
    var meta = ctx.widget || {};
    var cols = Math.max(1, Math.min(5, Number(meta.columns) || 5));
    document.documentElement.style.setProperty("--hp-cols", String(cols));
    entries = ctx.quick || [];
    var host = document.getElementById("hp-entries");
    if (!host) return;
    if (!entries.length) {
      host.innerHTML = '<div class="hp-empty">还没有选择源</div>';
      return;
    }
    host.innerHTML = entries.map(function (s, i) {
      var first = (s.name || "?").trim().slice(0, 1);
      return '<button type="button" class="hp-entry" data-index="' + i + '">' +
        '<span class="hp-icon">' + esc(first) + '</span>' +
        '<span class="hp-label">' + esc(s.name || "") + '</span></button>';
    }).join("");
  }
  document.addEventListener("click", function (e) {
    var node = e.target && e.target.closest ? e.target.closest(".hp-entry") : null;
    if (node) {
      var source = entries[Number(node.getAttribute("data-index"))];
      if (source) __HP.openSource(source.type, source.key);
    }
  });
  applyTheme(__HP.getContext().theme);
  render(__HP.getContext());
  __HP.on("data", render);
  __HP.on("theme", applyTheme);
})();
