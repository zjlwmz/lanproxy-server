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
}());
