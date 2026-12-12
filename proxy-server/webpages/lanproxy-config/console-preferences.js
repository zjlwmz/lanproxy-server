(function () {
    var theme;
    try {
        theme = localStorage.getItem("lanproxy.theme");
    } catch (error) {
        theme = null;
    }
    var root = document.documentElement;
    function applyTheme(value) {
        root.setAttribute("data-theme", value === "light" ? "light" : "dark");
    }
    applyTheme(theme);

    window.toggleConsoleTheme = function () {
        var next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
        applyTheme(next);
        try {
            localStorage.setItem("lanproxy.theme", next);
        } catch (error) {
            // The theme still applies to the current page when storage is unavailable.
        }
        return next;
    };

    window.loadConsoleLanguage = function (callback) {
        var language = /^zh\b/i.test(navigator.language || "") ? "zh-CN" : "en";
        root.lang = language;
        jQuery.i18n.properties({
            name: "lang",
            path: "/i18n/",
            mode: "map",
            language: language,
            encoding: "UTF-8",
            callback: callback
        });
    };

    var viewKey = "lanproxy.view";
    var viewPaths = {desktop: "/lanproxy-config/", mobile: "/mobile/"};
    function validView(value) {
        return value === "desktop" || value === "mobile";
    }

    window.consoleView = {
        initial: function () {
            var requested = new URLSearchParams(window.location.search).get("view");
            if (validView(requested)) return requested;
            try {
                var saved = localStorage.getItem(viewKey);
                if (validView(saved)) return saved;
            } catch (error) {
                // Fall back to screen width when storage is unavailable.
            }
            return window.matchMedia("(max-width: 760px)").matches ? "mobile" : "desktop";
        },
        remember: function (view) {
            if (!validView(view)) return;
            try {
                localStorage.setItem(viewKey, view);
            } catch (error) {
                // The switch still works for the current navigation.
            }
        },
        path: function (view) {
            return viewPaths[validView(view) ? view : "desktop"];
        }
    };

    document.addEventListener("DOMContentLoaded", function () {
        document.querySelectorAll("a[data-console-view]").forEach(function (link) {
            link.addEventListener("click", function () {
                window.consoleView.remember(link.dataset.consoleView);
            });
        });
    });
}());
