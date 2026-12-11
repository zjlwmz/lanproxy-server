(function ($) {
    "use strict";

    function label(key) {
        return $.i18n.prop("ports." + key);
    }

    window.createPortStatusGrid = function (options) {
        var selecting = typeof options.selectPort === "function";
        var anchor = Number(options.port) || 0;
        var page;
        var root = $("<section>", {"class": "port-status", "aria-label": label("title")});
        var toolbar = $("<div>", {"class": "port-status-toolbar"}).appendTo(root);
        var protocol = $("<select>", {"aria-label": label("protocol")})
            .append($("<option>", {value: "tcp", text: "TCP"}), $("<option>", {value: "udp", text: "UDP"}))
            .val(options.protocol);
        if (selecting) {
            toolbar.append($("<span>").text(options.protocol.toUpperCase()));
        } else {
            toolbar.append(protocol);
        }
        var jump = $("<form>", {"class": "port-status-toolbar"}).hide().appendTo(toolbar);
        var input = $("<input>", {
            type: "text", inputmode: "numeric", maxlength: 5, "class": "layui-input",
            "aria-label": label("port")
        }).appendTo(jump);
        $("<button>", {type: "submit", "class": "layui-btn layui-btn-primary layui-btn-sm", text: label("jump")})
            .appendTo(jump);
        var previous = button("previous").hide().appendTo(toolbar);
        var next = button("next").hide().appendTo(toolbar);
        var refresh = button("refresh").appendTo(toolbar);
        var range = $("<span>", {"class": "port-status-range"}).appendTo(toolbar);
        var legend = $("<div>", {"class": "port-status-legend"}).appendTo(root);
        $.each(["occupied", "free", "unknown"], function (_, status) {
            $("<span>", {"class": "port-status-" + status, "data-total": status, text: label(status)})
                .append($("<span>", {"class": "port-status-count"})).appendTo(legend);
        });
        if (selecting) {
            root.append($("<p>", {"class": "port-status-tip", text: label("snapshot")}));
        }
        var notice = $("<p>", {"class": "port-status-notice", role: "status"}).appendTo(root);
        var cells = $("<div>", {"class": "port-status-grid"}).appendTo(root);
        var request;
        var revision = 0;

        function button(key) {
            return $("<button>", {type: "button", "class": "layui-btn layui-btn-primary layui-btn-sm", text: label(key)});
        }

        function cancel() {
            revision += 1;
            if (request) {
                request.abort();
                request = null;
            }
        }

        function load() {
            cancel();
            var current = revision;
            previous.prop("disabled", true);
            next.prop("disabled", true);
            notice.text(label("loading"));
            legend.find(".port-status-count").empty();
            cells.empty();
            request = $.ajax({
                url: "/config/ports/status",
                type: "POST",
                contentType: "application/json; charset=utf-8",
                dataType: "json",
                timeout: 10000,
                data: JSON.stringify({protocol: protocol.val(), port: anchor})
            }).done(function (response) {
                if (current !== revision || !$.contains(document, root[0])) return;
                if (response.code !== 20000 || !response.data || !Array.isArray(response.data.ports)) {
                    notice.text(label("error"));
                    return;
                }
                page = response.data;
                anchor = page.start;
                var entireRange = page.rangeStart + "–" + page.rangeEnd;
                var multiplePages = page.start !== page.rangeStart || page.end !== page.rangeEnd;
                range.text(multiplePages ? page.start + "–" + page.end + " / " + entireRange : entireRange);
                input.attr("placeholder", entireRange);
                jump.toggle(multiplePages);
                previous.toggle(multiplePages).prop("disabled", page.start === page.rangeStart);
                next.toggle(multiplePages).prop("disabled", page.end === page.rangeEnd);
                notice.empty();
                var totals = {occupied: 0, free: 0, unknown: 0};
                var fragment = document.createDocumentFragment();
                $.each(page.ports, function (_, entry) {
                    totals[entry.status]++;
                    var clickable = selecting && entry.status === "free";
                    var detail = entry.reason === "configured" && $.trim(entry.proxyName)
                        ? entry.proxyName : label(entry.reason);
                    var description = entry.port + " · " + detail;
                    var cell = $(clickable ? "<button>" : "<span>", {
                        "class": "port-status-cell port-status-" + entry.status,
                        title: description, "aria-label": description, text: entry.port
                    });
                    if (clickable) {
                        cell.attr("type", "button").on("click", function () {
                            options.selectPort(entry.port);
                        });
                    }
                    fragment.appendChild(cell[0]);
                });
                cells.append(fragment);
                $.each(totals, function (status, count) {
                    legend.find("[data-total=" + status + "] .port-status-count").text(count);
                });
            }).fail(function (xhr) {
                if (current !== revision || !$.contains(document, root[0])) return;
                if (xhr.status === 401) {
                    window.location.href = "/";
                    return;
                }
                notice.text(label("error"));
            });
        }

        jump.on("submit", function (event) {
            event.preventDefault();
            var value = $.trim(input.val());
            var port = Number(value);
            if (!page || !/^\d{1,5}$/.test(value) || port < page.rangeStart || port > page.rangeEnd) {
                notice.text(label("invalid"));
                input.focus();
                return;
            }
            anchor = port;
            load();
        });
        previous.on("click", function () {
            anchor = page.start - 1;
            load();
        });
        next.on("click", function () {
            anchor = page.end + 1;
            load();
        });
        protocol.on("change", load);
        refresh.on("click", load);
        root.on("portstatus:dispose", cancel);
        load();
        return root;
    };
}(jQuery));
