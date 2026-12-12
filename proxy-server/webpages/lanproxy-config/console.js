window.clientList = [];
window.clientIndex = -1;

var currentPage;
var pageRequest;
var pageRevision = 0;
var clientConfigRevision;
var pageLabels = {
    "html/client/list.html": "menu.client.list",
    "html/client/add.html": "client.add",
    "html/client/edit.html": "client.edit",
    "html/lan/list.html": "lan.proxyconfig",
    "html/lan/add.html": "lan.addnewconfig",
    "html/lan/edit.html": "lan.editconfig",
    "html/statistics/list.html": "menu.client.statistics",
    "html/ports/list.html": "ports.title"
};

function translateUi(root) {
    root.find("[data-i18n]").each(function () {
        $(this).text($.i18n.prop(this.getAttribute("data-i18n")));
    });
    root.find("[data-i18n-placeholder]").each(function () {
        var label = $.i18n.prop(this.getAttribute("data-i18n-placeholder"));
        $(this).attr({placeholder: label, "aria-label": label});
    });
}

function showApiError(xhr) {
    var message = xhr.responseJSON && xhr.responseJSON.message || $.i18n.prop("console.error");
    layer.alert($("<div>").text(message).html(), {title: $.i18n.prop("public.tips")});
}

function api_invoke(uri, params, callback, onError) {
    var mutating = uri === "/config/update" || uri === "/logout";
    var loading = mutating ? layer.load(1, {shade: [0.12, "#07101e"]}) : null;
    function report(xhr) {
        if (xhr.status === 401 || (xhr.responseJSON && xhr.responseJSON.code === 40100)) {
            window.location.href = "/";
            return;
        }
        if (onError) {
            onError(xhr);
        } else {
            showApiError(xhr);
        }
    }

    return $.ajax({
        url: uri,
        data: JSON.stringify(params),
        type: "POST",
        dataType: "json",
        contentType: "application/json; charset=utf-8",
        timeout: 12000
    }).always(function () {
        if (loading !== null) layer.close(loading);
    }).done(function (data) {
        if (data.code === 20000) {
            if (callback) callback(data);
        } else {
            report({responseJSON: data});
        }
    }).fail(function (xhr, status) {
        if (status !== "abort") report(xhr);
    });
}

function setMobileNav(open) {
    $(".console-shell").toggleClass("nav-open", open);
    $(".nav-toggle").attr("aria-expanded", String(open));
}

function updateNavSelection() {
    $(".console-side [data-page], .client-nav-item").removeClass("is-current").removeAttr("aria-current");
    var page = currentPage;
    if (/^html\/lan\//.test(page)) {
        $(".client-nav-item").eq(Number(clientIndex)).addClass("is-current").attr("aria-current", "page");
        return;
    }
    if (page === "html/client/edit.html") page = "html/client/list.html";
    $(".console-side [data-page]").filter(function () {
        return $(this).attr("data-page") === page;
    }).addClass("is-current").attr("aria-current", "page");
}

function renderClientNav() {
    var list = $("#client-navigation").empty();
    $("#nav-client-count").text(clientList.length);
    clientList.forEach(function (client, index) {
        var online = Number(client.status) === 1;
        var button = $("<button>", {type: "button", "class": "nav-link client-nav-item", title: client.name});
        $("<span>", {"class": "client-dot" + (online ? " is-online" : ""), "aria-hidden": "true"}).appendTo(button);
        $("<span>", {"class": "nav-label"}).text(client.name).appendTo(button);
        $("<span>", {"class": "nav-count"}).text((client.proxyMappings || []).length).appendTo(button);
        button.on("click", function () {
            window.clientIndex = index;
            load_page("html/lan/list.html");
        }).appendTo(list);
    });
    if (!clientList.length) {
        $("<p>", {"class": "nav-empty"}).text($.i18n.prop("console.no_clients")).appendTo(list);
    }
    updateNavSelection();
}

function setClientConfig(clients, revision) {
    var active = clientList[clientIndex];
    clientList = clients;
    clientConfigRevision = revision;
    clientIndex = active ? clients.findIndex(function (client) { return client.clientKey === active.clientKey; }) : -1;
    renderClientNav();
}

function clientConfigSnapshot() {
    return {clients: clientList, revision: clientConfigRevision};
}

function saveClientConfig(base, clients, done, conflict) {
    return api_invoke("/config/update", {revision: base.revision, clients: clients}, function (response) {
        setClientConfig(clients, response.revision);
        done();
    }, function (xhr) {
        if (xhr.status === 409 || (xhr.responseJSON && xhr.responseJSON.code === 40900)) {
            if (conflict) conflict();
            else layer.alert($.i18n.prop("console.config_conflict"));
        } else {
            showApiError(xhr);
        }
    });
}

function createConfigDraft(form, describeCurrent) {
    var base = clientConfigSnapshot();
    var submit = form.find("[type=submit]");
    var notice = $("<div>", {"class": "config-recovery", hidden: true});
    var status = $("<p>", {role: "status"}).appendTo(notice);
    var reload = $("<button>", {type: "button", "class": "layui-btn layui-btn-primary",
        text: $.i18n.prop("console.reload_config")}).appendTo(notice);
    form.find(".form-actions").before(notice);
    reload.on("click", function () {
        reload.prop("disabled", true);
        api_invoke("/config/detail", {}, function (response) {
            if (!$.contains(document, form[0])) return;
            setClientConfig(response.data, response.revision);
            var current = describeCurrent(response.data);
            if (current === null) {
                status.text($.i18n.prop("console.config_removed"));
                reload.prop("hidden", false);
                return;
            }
            base = clientConfigSnapshot();
            status.text([$.i18n.prop("console.config_review"), current].filter(Boolean).join(" "));
            reload.prop("hidden", true);
            submit.prop("disabled", false);
        }).always(function () { reload.prop("disabled", false); });
    });
    return {
        snapshot: function () { return base && base.revision ? base : null; },
        conflict: function () {
            if (!$.contains(document, form[0])) return;
            base = null;
            submit.prop("disabled", true);
            status.text($.i18n.prop("console.config_conflict"));
            reload.prop("hidden", false);
            notice.prop("hidden", false);
            reload.focus();
        }
    };
}

function mountClientForm(editing) {
    var form = $("#client-form");
    var key = form.find("[name=clientKey]");
    var name = form.find("[name=name]");
    var submit = form.find("[type=submit]");
    var existing = editing ? clientList[clientIndex] : null;
    var draft;

    function prepare() {
        draft = createConfigDraft(form, function (clients) {
            if (!editing) return "";
            var client = clients.find(function (item) { return item.clientKey === existing.clientKey; });
            return client ? $.i18n.prop("client.name") + " · " + (client.name || "—") : null;
        });
    }

    if (editing) {
        name.val(existing.name);
        key.val(existing.clientKey);
    }
    if (clientConfigRevision) {
        prepare();
    } else {
        submit.prop("disabled", true);
        api_invoke("/config/detail", {}, function (response) {
            if (!$.contains(document, form[0])) return;
            setClientConfig(response.data, response.revision);
            prepare();
            submit.prop("disabled", false);
        });
    }

    form.find(".random-key").on("click", function () {
        var bytes = new Uint8Array(16);
        window.crypto.getRandomValues(bytes);
        var value = Array.prototype.map.call(bytes, function (byte) {
            return ("0" + byte.toString(16)).slice(-2);
        }).join("");
        key.val(value).focus();
    });
    form.find(".back").on("click", function () { load_page("html/client/list.html"); });
    form.on("submit", function (event) {
        event.preventDefault();
        var base = draft && draft.snapshot();
        if (!base || submit.prop("disabled")) return;
        var values = {name: $.trim(name.val()), clientKey: $.trim(key.val())};
        if (!values.name || !values.clientKey) {
            layer.alert($.i18n.prop(values.name ? "client.notice.inputkey" : "client.notice.inputname"));
            return;
        }
        var updated = $.extend(true, [], base.clients);
        if (editing) {
            var client = updated.find(function (item) { return item.clientKey === existing.clientKey; });
            $.extend(client, values);
        } else {
            updated.push($.extend({proxyMappings: []}, values));
        }
        submit.prop("disabled", true);
        saveClientConfig(base, updated, function () {
            if (!$.contains(document, form[0])) return;
            load_page("html/client/list.html");
            layer.msg($.i18n.prop("lan.status.saved"));
        }, draft.conflict).always(function () { submit.prop("disabled", !draft.snapshot()); });
    });
}

function mountTunnelEditor(editing) {
    var form = $("#tunnel-fields");
    var submit = form.find("[type=submit]");
    var clientKey = clientList[clientIndex].clientKey;
    var original = editing ? clientList[clientIndex].proxyMappings[mappingIndex] : null;

    function findClient(clients) {
        return clients.find(function (client) { return client.clientKey === clientKey; });
    }
    function findMapping(client) {
        return client.proxyMappings.findIndex(function (entry) { return entry.inetPort === original.inetPort; });
    }
    var draft = createConfigDraft(form, function (clients) {
        var client = findClient(clients);
        if (!client) return null;
        if (!editing) return client.name || "";
        var mapping = client.proxyMappings[findMapping(client)];
        return mapping ? [mapping.name, mapping.inetPort, mapping.lan, (mapping.protocol || "tcp").toUpperCase()].join(" · ") : null;
    });

    if (original) {
        form.find("[name=name]").val(original.name);
        form.find("[name=inetPort]").val(original.inetPort);
        form.find("[name=lan]").val(original.lan);
        form.find("[name=protocol]").val((original.protocol || "tcp").toLowerCase());
    }
    form.on("submit", function (event) {
        event.preventDefault();
        var base = draft.snapshot();
        if (!base || submit.prop("disabled")) return;
        var name = $.trim(form.find("[name=name]").val());
        var port = $.trim(form.find("[name=inetPort]").val());
        var target = $.trim(form.find("[name=lan]").val());
        var protocol = form.find("[name=protocol]").val() || "tcp";
        var error = !name ? "lan.notice.inputname" : !check_port(port) ? "lan.notice.errorport"
            : !check_lan(target) && (!original || target !== original.lan) ? "lan.notice.errorlan" : "";
        if (error) {
            layer.alert($.i18n.prop(error));
            return;
        }
        var updated = $.extend(true, [], base.clients);
        var client = findClient(updated);
        var mapping = {name: name, inetPort: Number(port), lan: target, protocol: protocol};
        if (editing) client.proxyMappings[findMapping(client)] = mapping;
        else client.proxyMappings.push(mapping);
        submit.prop("disabled", true);
        saveClientConfig(base, updated, function () {
            if (!$.contains(document, form[0])) return;
            load_page("html/lan/list.html");
            layer.msg($.i18n.prop("lan.status.saved"));
        }, draft.conflict).always(function () { submit.prop("disabled", !draft.snapshot()); });
    });
    form.find(".back").on("click", function () { load_page("html/lan/list.html"); });
}

function load_page(url) {
    if (!pageLabels[url]) return;
    if ((/^html\/lan\//.test(url) || url === "html/client/edit.html") && !clientList[clientIndex]) {
        url = "html/client/list.html";
    }

    currentPage = url;
    var revision = ++pageRevision;
    if (pageRequest) pageRequest.abort();
    setMobileNav(false);
    updateNavSelection();

    var main = $("#console-main");
    main.find(".port-status").trigger("portstatus:dispose");
    var currentClient = /^html\/lan\//.test(url) ? clientList[clientIndex] : null;
    $("#console-location").text(currentClient ? currentClient.name + " / " + $.i18n.prop(pageLabels[url])
        : $.i18n.prop(pageLabels[url]));
    main.empty().append($("<p>", {"class": "workspace-message", role: "status"}).text($.i18n.prop("console.loading")));

    pageRequest = $.ajax({url: url, dataType: "html", timeout: 10000}).done(function (html) {
        if (revision !== pageRevision) return;
        main.html(html);
        translateUi(main);
        $(window).scrollTop(0);
    }).fail(function (_, status) {
        if (revision !== pageRevision || status === "abort") return;
        var message = $("<div>", {"class": "workspace-message", role: "status"})
            .append($("<p>").text($.i18n.prop("console.error")));
        $("<button>", {type: "button", "class": "layui-btn layui-btn-primary", text: $.i18n.prop("console.retry")})
            .on("click", function () { load_page(url); }).appendTo(message);
        main.empty().append(message);
    }).always(function () {
        if (revision === pageRevision) pageRequest = null;
    });
}

function check_lan(ip) {
    var match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3}):(\d{1,5})$/.exec(ip);
    return Boolean(match && match.slice(1, 5).every(function (octet) { return Number(octet) <= 255; })
        && check_port(match[5]));
}

function check_port(port) {
    return /^\d{1,5}$/.test(port) && Number(port) >= 1 && Number(port) <= 65535;
}

loadConsoleLanguage(function () {
    translateUi($(document));
    document.title = $.i18n.prop("console.name") + " · LanProxy";
    function updateThemeButton() {
        var dark = document.documentElement.getAttribute("data-theme") === "dark";
        var label = $.i18n.prop(dark ? "console.light_theme" : "console.dark_theme");
        $("#theme-toggle").attr({title: label, "aria-label": label}).find(".theme-glyph").text(dark ? "☀" : "☾");
    }
    updateThemeButton();
    $("#theme-toggle").on("click", function () {
        toggleConsoleTheme();
        updateThemeButton();
    });
    $(".nav-toggle").on("click", function () {
        setMobileNav(!$(".console-shell").hasClass("nav-open"));
    });
    $(".nav-scrim").on("click", function () { setMobileNav(false); });
    $(document).on("keydown", function (event) {
        if (event.key === "Escape" && $(".console-shell").hasClass("nav-open")) {
            setMobileNav(false);
            $(".nav-toggle").focus();
        }
    });
    $(".console-side [data-page]").on("click", function () {
        load_page($(this).attr("data-page"));
    });
    $(".logout").on("click", function () {
        api_invoke("/logout", {}, function () { window.location.href = "/"; });
    });
    layui.use("layer", function () {
        window.layer = layui.layer;
        load_page("html/client/list.html");
    });
});
