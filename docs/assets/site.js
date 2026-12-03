(function () {
  "use strict";

  var root = document.documentElement;
  var STORAGE_KEY = "nirowear-theme";

  function applyTheme(theme) {
    var next = theme === "dark" ? "dark" : "light";
    root.setAttribute("data-theme", next);

    var toggle = document.getElementById("theme-toggle");
    if (toggle) {
      toggle.setAttribute("aria-pressed", String(next === "dark"));
      toggle.textContent = next === "dark" ? "Light paper" : "Dark dial";
    }

    var logos = document.querySelectorAll(".brand-mark-img");
    for (var i = 0; i < logos.length; i++) {
      var img = logos[i];
      var lightSrc = img.getAttribute("data-light-src");
      var darkSrc = img.getAttribute("data-dark-src");
      if (lightSrc && darkSrc) {
        img.src = next === "dark" ? darkSrc : lightSrc;
      }
    }
  }

  function initTheme() {
    var current = root.getAttribute("data-theme") || "light";
    applyTheme(current);

    var toggle = document.getElementById("theme-toggle");
    if (!toggle) return;
    toggle.addEventListener("click", function () {
      var active = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
      applyTheme(active);
      try {
        localStorage.setItem(STORAGE_KEY, active);
      } catch (e) {
        // Ignore storage errors in restricted browsing modes.
      }
    });
  }

  function initDrawer() {
    var trigger = document.getElementById("menu-toggle");
    var drawer = document.getElementById("mobile-drawer");
    if (!trigger || !drawer) return;

    function setOpen(open) {
      drawer.hidden = !open;
      trigger.setAttribute("aria-expanded", String(open));
      if (open) {
        var first = drawer.querySelector("a, button");
        if (first) first.focus();
      } else {
        trigger.focus();
      }
    }

    trigger.addEventListener("click", function () {
      setOpen(drawer.hidden);
    });

    drawer.addEventListener("click", function (e) {
      if (e.target.closest("a")) {
        drawer.hidden = true;
        trigger.setAttribute("aria-expanded", "false");
      }
    });

    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape" && !drawer.hidden) {
        setOpen(false);
      }
    });
  }

  function initDialSwitcher() {
    var buttons = document.querySelectorAll("[data-dial-btn]");
    var img = document.getElementById("hero-dial-img");
    var titleEl = document.getElementById("hero-dial-title");
    var capEl = document.getElementById("hero-dial-caption");
    if (!buttons.length || !img) return;

    for (var i = 0; i < buttons.length; i++) {
      buttons[i].addEventListener("click", function (e) {
        var btn = e.currentTarget;
        for (var j = 0; j < buttons.length; j++) {
          buttons[j].setAttribute("aria-pressed", "false");
        }
        btn.setAttribute("aria-pressed", "true");
        img.src = btn.getAttribute("data-src");
        img.alt = btn.getAttribute("data-alt") || "";
        if (titleEl) titleEl.textContent = btn.getAttribute("data-title") || "";
        if (capEl) capEl.textContent = btn.getAttribute("data-caption") || "";
      });
    }
  }

  function initTabs() {
    var tablists = document.querySelectorAll('[role="tablist"]');
    for (var t = 0; t < tablists.length; t++) {
      (function (list) {
        var tabs = Array.prototype.slice.call(list.querySelectorAll('[role="tab"]'));
        if (!tabs.length) return;

        function activate(tab, moveFocus) {
          for (var i = 0; i < tabs.length; i++) {
            var selected = tabs[i] === tab;
            tabs[i].setAttribute("aria-selected", String(selected));
            tabs[i].setAttribute("tabindex", selected ? "0" : "-1");
            var panelId = tabs[i].getAttribute("aria-controls");
            if (panelId) {
              var panel = document.getElementById(panelId);
              if (panel) panel.hidden = !selected;
            }
          }
          if (moveFocus) tab.focus();
        }

        for (var k = 0; k < tabs.length; k++) {
          tabs[k].addEventListener("click", function (e) {
            activate(e.currentTarget, false);
          });
          tabs[k].addEventListener("keydown", function (e) {
            var idx = tabs.indexOf(e.currentTarget);
            if (e.key === "ArrowRight" || e.key === "ArrowDown") {
              e.preventDefault();
              activate(tabs[(idx + 1) % tabs.length], true);
            } else if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
              e.preventDefault();
              activate(tabs[(idx - 1 + tabs.length) % tabs.length], true);
            } else if (e.key === "Home") {
              e.preventDefault();
              activate(tabs[0], true);
            } else if (e.key === "End") {
              e.preventDefault();
              activate(tabs[tabs.length - 1], true);
            }
          });
        }
      })(tablists[t]);
    }
  }

  function copyText(value) {
    if (navigator.clipboard && window.isSecureContext) {
      return navigator.clipboard.writeText(value);
    }
    return new Promise(function (resolve, reject) {
      var ta = document.createElement("textarea");
      ta.value = value;
      ta.setAttribute("readonly", "");
      ta.style.position = "fixed";
      ta.style.left = "-9999px";
      document.body.appendChild(ta);
      ta.select();
      try {
        var ok = document.execCommand("copy");
        document.body.removeChild(ta);
        if (ok) resolve();
        else reject(new Error("Copy failed"));
      } catch (err) {
        document.body.removeChild(ta);
        reject(err);
      }
    });
  }

  function initCopyButtons() {
    var btns = document.querySelectorAll("[data-copy]");
    var live = document.getElementById("copy-status");
    for (var i = 0; i < btns.length; i++) {
      (function (btn) {
        var original = btn.textContent;
        var timer = null;
        btn.addEventListener("click", function () {
          var text = btn.getAttribute("data-copy") || "";
          copyText(text).then(function () {
            if (timer) clearTimeout(timer);
            btn.textContent = "Copied";
            if (live) live.textContent = "Copied to clipboard.";
            timer = setTimeout(function () {
              btn.textContent = original;
            }, 2000);
          }).catch(function () {
            btn.textContent = "Select text";
            if (live) live.textContent = "Clipboard unavailable. Select and copy manually.";
          });
        });
      })(btns[i]);
    }
  }

  function initChangelogFilter() {
    var search = document.getElementById("release-search");
    var seriesBtns = document.querySelectorAll("[data-series]");
    var items = document.querySelectorAll("[data-release-item]");
    var countEl = document.getElementById("release-count");
    var emptyEl = document.getElementById("release-empty");
    var resetBtn = document.getElementById("release-reset");
    if (!items.length) return;

    var activeSeries = "all";

    function update() {
      var q = search ? search.value.trim().toLowerCase() : "";
      var visible = 0;
      for (var i = 0; i < items.length; i++) {
        var el = items[i];
        var itemSeries = el.getAttribute("data-series-group") || "";
        var hay = el.textContent.toLowerCase();
        var matchesSeries = activeSeries === "all" || itemSeries === activeSeries;
        var matchesQuery = !q || hay.indexOf(q) !== -1;
        var show = matchesSeries && matchesQuery;
        el.hidden = !show;
        if (show) visible++;
      }
      if (countEl) {
        countEl.textContent =
          "Showing " + visible + " of " + items.length + " recorded releases.";
      }
      if (emptyEl) {
        emptyEl.hidden = visible > 0;
      }
    }

    if (search) {
      search.addEventListener("input", update);
    }

    for (var i = 0; i < seriesBtns.length; i++) {
      seriesBtns[i].addEventListener("click", function (e) {
        var btn = e.currentTarget;
        activeSeries = btn.getAttribute("data-series") || "all";
        for (var j = 0; j < seriesBtns.length; j++) {
          seriesBtns[j].setAttribute("aria-pressed", String(seriesBtns[j] === btn));
        }
        update();
      });
    }

    if (resetBtn) {
      resetBtn.addEventListener("click", function () {
        if (search) search.value = "";
        activeSeries = "all";
        for (var j = 0; j < seriesBtns.length; j++) {
          seriesBtns[j].setAttribute(
            "aria-pressed",
            String(seriesBtns[j].getAttribute("data-series") === "all")
          );
        }
        update();
        if (search) search.focus();
      });
    }

    update();
  }

  document.addEventListener("DOMContentLoaded", function () {
    initTheme();
    initDrawer();
    initDialSwitcher();
    initTabs();
    initCopyButtons();
    initChangelogFilter();
  });
})();
