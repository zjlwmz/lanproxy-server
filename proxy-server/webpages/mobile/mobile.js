(() => {
    "use strict";

    const labels = {
        desktop: ["桌面版", "Desktop"],
        logout: ["退出", "Sign out"],
        back: ["返回客户端", "Back to clients"],
        refresh: ["刷新", "Refresh"],
        close: ["关闭", "Close"],
        clients: ["客户端", "Clients"],
        ports: ["端口", "Ports"],
        traffic: ["流量", "Traffic"],
        navigation: ["控制台导航", "Console navigation"],
        protocol: ["协议", "Protocol"],
        lightTheme: ["切换到浅色主题", "Switch to light theme"],
        darkTheme: ["切换到深色主题", "Switch to dark theme"],
        clientsDescription: ["查看在线状态，点按客户端排查隧道。", "View online status and open a client to inspect its tunnels."],
        tunnelsDescription: ["查看公网监听状态，按需检测 TCP 内网服务。", "View public listeners and check TCP backends on demand."],
        portsDescription: ["查看服务端配置的公网端口范围。", "View the server's configured public port range."],
        trafficDescription: ["查看服务端采集的流量和连接数。", "View traffic and connections recorded by the server."],
        loading: ["正在读取数据…", "Loading…"],
        loadFailed: ["读取失败，请重试。", "Could not load data. Try refreshing."],
        statusFailed: ["无法读取监听状态，请刷新重试。", "Could not read listener status. Try refreshing."],
        logoutFailed: ["退出失败，请重试。", "Could not sign out. Try again."],
        clientRemoved: ["该客户端已被移除。", "This client has been removed."],
        clientEmpty: ["暂无客户端", "No clients configured"],
        tunnelEmpty: ["暂无隧道", "No tunnels configured"],
        unnamedClient: ["未命名客户端", "Unnamed client"],
        unnamedTunnel: ["未命名隧道", "Unnamed tunnel"],
        clientOnline: ["客户端在线", "Client online"],
        clientOffline: ["客户端离线", "Client offline"],
        online: ["在线", "Online"],
        offline: ["离线", "Offline"],
        hostIp: ["主机 IP", "Host IP"],
        tunnelCount: ["隧道数", "Tunnels"],
        publicPort: ["公网端口", "Public port"],
        target: ["内网地址", "Backend address"],
        listening: ["已监听", "Listening"],
        not_listening: ["未监听", "Not listening"],
        bind_failed: ["绑定失败", "Bind failed"],
        listenerUnknown: ["监听状态未知", "Listener status unknown"],
        port_in_use: ["端口已被占用", "Port already in use"],
        bind_error: ["无法绑定端口", "Could not bind port"],
        check: ["检测", "Check"],
        unchecked: ["内网服务待检测", "Backend not checked"],
        checking: ["正在检测内网服务…", "Checking backend…"],
        reachable: ["内网服务可达", "Backend reachable"],
        unreachable: ["内网服务不可达", "Backend unreachable"],
        timeout: ["检测超时", "Check timed out"],
        error: ["检测失败", "Check failed"],
        configChanged: ["隧道配置已变化，请刷新后重试。", "Tunnel configuration changed. Refresh and try again."],
        checkedAt: ["检测时间", "Checked at"],
        free: ["空闲", "Free"],
        occupied: ["占用", "In use"],
        unknown: ["无法判断", "Unknown"],
        configured: ["已配置隧道", "Configured tunnel"],
        portRange: ["端口范围", "Port range"],
        previous: ["上一页", "Previous"],
        next: ["下一页", "Next"],
        total: ["总计", "Total"],
        inbound: ["入站流量", "Inbound"],
        outbound: ["出站流量", "Outbound"],
        connections: ["连接数", "Connections"],
        trafficEmpty: ["暂无流量数据", "No traffic data"],
        addClient: ["新增客户端", "Add client"],
        editClient: ["编辑客户端", "Edit client"],
        deleteClient: ["删除客户端", "Delete client"],
        addTunnel: ["新增隧道", "Add tunnel"],
        editTunnel: ["编辑隧道", "Edit tunnel"],
        deleteTunnel: ["删除隧道", "Delete tunnel"],
        clientName: ["客户端名称", "Client name"],
        tunnelName: ["隧道名称", "Tunnel name"],
        clientSecret: ["客户端密钥", "Client key"],
        keepSecret: ["留空沿用当前密钥", "Leave empty to keep the current key"],
        keyWarning: ["更换密钥后，客户端需要使用新密钥重新连接。", "After a key change, reconnect the client with the new key."],
        generateKey: ["生成密钥", "Generate key"],
        showKey: ["显示密钥", "Show key"],
        hideKey: ["隐藏密钥", "Hide key"],
        choosePort: ["查看端口", "View ports"],
        generatePort: ["自动生成", "Auto-generate"],
        noFreePort: ["没有可用空闲端口", "No free ports available"],
        invalidPort: ["请输入有效的公网端口。", "Enter a valid public port."],
        invalidTarget: ["请输入有效的 IPv4 地址和端口，例如 127.0.0.1:8080。", "Enter a valid IPv4 address and port, such as 127.0.0.1:8080."],
        requiredField: ["请填写名称和必填字段。", "Fill in the name and required fields."],
        save: ["保存", "Save"],
        saved: ["配置已保存", "Configuration saved"],
        saveFailed: ["保存失败，请重试。", "Could not save configuration. Try again."],
        cancel: ["取消", "Cancel"],
        remove: ["确认删除", "Confirm deletion"],
        removeClientPrompt: ["将删除该客户端及其隧道。隧道数", "This will delete the client and its tunnels. Tunnels"],
        removeTunnelPrompt: ["将删除该隧道并释放公网端口。", "This will delete the tunnel and release its public port."],
        reloadConfig: ["读取最新配置", "Load latest configuration"],
        versionConflict: ["其他页面已修改配置。请读取最新配置，输入内容会保留。", "Configuration changed elsewhere. Load the latest configuration to continue. Your inputs will be kept."],
        reviewConfig: ["输入内容已保留，请核对当前配置。", "Your inputs were kept. Review the current configuration before saving."],
        removedConfig: ["该项目已删除或标识已变更。输入内容已保留，请返回列表后继续。", "This item was removed or its identifier changed. Return to the list to continue."],
        pickerHelp: ["点按空闲端口即可填入表单。", "Tap a free port to fill it in."]
    };
    const chinese = /^zh\b/i.test(navigator.language || "");
    document.documentElement.lang = chinese ? "zh-CN" : "en";
    const t = key => labels[key][chinese ? 0 : 1];
    const numberFormat = new Intl.NumberFormat(document.documentElement.lang, {maximumFractionDigits: 1});
    const $ = id => document.getElementById(id);
    const title = $("page-title");
    const description = $("page-description");
    const back = $("back");
    const refresh = $("refresh");
    const content = $("view-content");
    const message = $("view-message");
    const navigation = document.querySelector(".mobile-nav");
    const portControls = $("port-controls");
    const protocolButtons = portControls.querySelectorAll("button[data-protocol]");
    const portDialog = $("port-dialog");
    const theme = $("theme");
    const logout = $("logout");
    const configDialog = $("config-dialog");
    const configForm = $("config-form");
    const configFields = $("config-fields");
    const configMessage = $("config-message");
    const configSubmit = $("config-submit");
    const configReload = $("config-reload");
    const configCancel = $("config-cancel");
    const picker = $("picker-dialog");
    const pickerMessage = $("picker-message");
    const pickerContent = $("picker-content");
    let editor;
    let pickerRequest;

    let view = "clients";
    let clientKey = null;
    let protocol = "tcp";
    let anchor = 0;
    let load;
    let leaving = false;

    function element(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text != null) node.textContent = text;
        return node;
    }

    function button(label, className = "mobile-button") {
        const node = element("button", className, label);
        node.type = "button";
        return node;
    }

    function messageText(node, text = "", error = false) {
        node.textContent = text;
        node.hidden = !text;
        node.classList.toggle("error", error);
    }

    function signIn() {
        if (leaving) return;
        leaving = true;
        window.location.replace("/?view=mobile");
    }

    function api(path, parameters, scope) {
        return apiResponse(path, parameters, scope).then(response => response.data);
    }

    async function apiResponse(path, parameters, scope) {
        const request = new AbortController();
        const cancel = () => request.abort();
        if (scope) {
            if (scope.aborted) cancel();
            else scope.addEventListener("abort", cancel, {once: true});
        }
        const timeout = setTimeout(cancel, 12000);
        try {
            const response = await fetch(path, {
                method: "POST",
                credentials: "same-origin",
                headers: {"Content-Type": "application/json; charset=utf-8"},
                body: JSON.stringify(parameters),
                signal: request.signal
            });
            if (response.status === 401) signIn();
            const payload = await response.json();
            if (payload.code === 40100) signIn();
            if (!response.ok || payload.code !== 20000) {
                const error = new Error("API request failed");
                error.changed = response.status === 404 || payload.code === 40400;
                error.conflict = response.status === 409 || payload.code === 40900;
                error.detail = payload.message;
                throw error;
            }
            return payload;
        } finally {
            clearTimeout(timeout);
            if (scope) scope.removeEventListener("abort", cancel);
        }
    }

    function setViewLabel(name, details) {
        title.textContent = name;
        description.textContent = details;
        document.title = name + " · LanProxy";
    }

    function enter(nextView, client = null) {
        view = nextView;
        messageText($("save-message"));
        clientKey = client ? client.clientKey : null;
        navigation.querySelectorAll("[data-view]").forEach(tab => {
            if (tab.dataset.view === view) tab.setAttribute("aria-current", "page");
            else tab.removeAttribute("aria-current");
        });
        portControls.hidden = view !== "ports";
        back.hidden = !client;
        setViewLabel(client ? client.name || t("unnamedClient") : t(view),
            t(client ? "tunnelsDescription" : view + "Description"));
        window.scrollTo(0, 0);
        title.focus({preventScroll: true});
        refreshView();
    }

    async function refreshView() {
        if (load) load.abort();
        load = new AbortController();
        const signal = load.signal;
        refresh.disabled = true;
        content.replaceChildren();
        content.setAttribute("aria-busy", "true");
        messageText(message, t("loading"));
        try {
            if (view === "clients") await loadClients(clientKey, signal);
            else if (view === "ports") await loadPorts(protocol, anchor, signal);
            else await loadTraffic(signal);
        } catch (error) {
            if (!signal.aborted && !leaving) messageText(message, t("loadFailed"), true);
        } finally {
            if (!signal.aborted && !leaving) {
                refresh.disabled = false;
                content.removeAttribute("aria-busy");
            }
        }
    }

    function cardList() {
        const list = element("div", "cards");
        content.append(list);
        return list;
    }

    function badge(label, tone = "", className = "") {
        return element("span", ["badge", tone, className].filter(Boolean).join(" "), label);
    }

    function facts(className, entries) {
        const list = element("dl", className);
        for (const [label, value] of entries) {
            const item = element("div");
            item.append(element("dt", "", label), element("dd", "", value));
            list.append(item);
        }
        return list;
    }

    async function loadClients(selectedKey, signal) {
        const snapshot = await apiResponse("/config/detail", {}, signal);
        const clients = snapshot.data;
        if (signal.aborted || leaving) return;
        if (selectedKey === null) {
            renderClients(snapshot);
            return;
        }
        const client = clients.find(item => item.clientKey === selectedKey);
        if (!client) {
            messageText(message, t("clientRemoved"), true);
            return;
        }
        setViewLabel(client.name || t("unnamedClient"), t("tunnelsDescription"));
        let status;
        try {
            status = await api("/config/tunnels/status", {clientKey: selectedKey}, signal);
        } catch (error) {
            if (error.changed && !signal.aborted && !leaving) {
                messageText(message, t("clientRemoved"), true);
                return;
            }
        }
        if (!signal.aborted && !leaving) renderTunnels(snapshot, client, status, signal);
    }

    function renderClients(snapshot) {
        const clients = snapshot.data;
        const toolbar = element("div", "config-actions config-toolbar");
        toolbar.append(action("addClient", () => editClient(snapshot), "primary-button"));
        content.append(toolbar);
        messageText(message, clients.length ? "" : t("clientEmpty"));
        if (!clients.length) return;
        const cards = cardList();
        for (const client of clients) {
            const online = Number(client.status) === 1;
            const card = button(null, "card client-card");
            const heading = element("span", "card-heading");
            heading.append(
                element("strong", "", client.name || t("unnamedClient")),
                badge(t(online ? "online" : "offline"), online ? "positive" : "", "online-badge")
            );
            const metadata = element("span", "metadata card-heading");
            const host = element("span", "", t("hostIp") + " ");
            host.append(element("span", "code", client.hostIp || "—"));
            const count = (client.proxyMappings || []).length;
            metadata.append(host, element("span", "", t("tunnelCount") + " " + count));
            card.append(heading, metadata);
            card.addEventListener("click", () => enter("clients", client));
            cards.append(card);
        }
    }

    function tunnelProtocol(mapping) {
        return String(mapping.protocol || "tcp").toLowerCase();
    }

    function listenerStatus(entry) {
        const row = element("div", "listener-row");
        const statuses = ["listening", "not_listening", "bind_failed"];
        const status = statuses.includes(entry?.status) ? entry.status : "listenerUnknown";
        const tone = status === "listening" ? "positive" : status === "bind_failed" ? "negative" : "";
        row.append(badge(t(status), tone));
        if (status === "bind_failed") {
            row.append(element("span", "muted", t(entry.reason === "port_in_use" ? "port_in_use" : "bind_error")));
        }
        return row;
    }

    function renderTunnels(snapshot, client, status, signal) {
        const mappings = client.proxyMappings || [];
        const online = status ? status.clientOnline : Number(client.status) === 1;
        const summary = element("div", "card config-toolbar");
        const clientHeading = element("div", "card-heading");
        clientHeading.append(badge(t(online ? "clientOnline" : "clientOffline"), online ? "positive" : "", "online-badge"));
        const clientActions = element("div", "config-actions");
        clientActions.append(action("editClient", () => editClient(snapshot, client)),
            action("deleteClient", () => deleteClient(snapshot, client), "danger-button"));
        clientHeading.append(clientActions);
        const tunnelActions = element("div", "config-actions tunnel-actions");
        tunnelActions.append(action("addTunnel", () => editTunnel(snapshot, client), "primary-button"));
        summary.append(clientHeading, tunnelActions);
        content.append(summary);
        messageText(message, status ? "" : t("statusFailed"), !status);
        if (!mappings.length) {
            content.append(element("p", "message", t("tunnelEmpty")));
            return;
        }
        const entries = new Map((status?.tunnels || []).map(entry => [entry.protocol + "/" + entry.port, entry]));
        const cards = cardList();
        for (const mapping of mappings) {
            const protocolName = tunnelProtocol(mapping);
            const card = element("article", "card");
            const heading = element("div", "card-heading");
            heading.append(element("h2", "", mapping.name || t("unnamedTunnel")), badge(protocolName.toUpperCase()));
            card.append(heading, facts("tunnel-facts", [
                [t("publicPort"), mapping.inetPort],
                [t("target"), mapping.lan || "—"]
            ]), listenerStatus(entries.get(protocolName + "/" + mapping.inetPort)));
            if (protocolName === "tcp") card.append(probeControl(client, mapping, signal));
            const actions = element("div", "config-actions tunnel-actions");
            actions.append(action("editTunnel", () => editTunnel(snapshot, client, mapping)),
                action("deleteTunnel", () => deleteTunnel(snapshot, client, mapping), "danger-button"));
            card.append(actions);
            cards.append(card);
        }
    }

    function probeControl(client, mapping, signal) {
        const row = element("div", "probe-row");
        const result = element("div", "probe-result");
        result.setAttribute("role", "status");
        const label = element("span", "", t("unchecked"));
        const time = element("small");
        time.hidden = true;
        result.append(label, time);
        const check = button(t("check"), "mobile-button probe-button");
        check.setAttribute("aria-label", t("check") + " " + (mapping.name || mapping.inetPort));
        check.addEventListener("click", async () => {
            check.disabled = true;
            label.textContent = t("checking");
            label.className = "";
            time.hidden = true;
            try {
                const data = await api("/config/tunnels/check", {
                    clientKey: client.clientKey,
                    port: mapping.inetPort,
                    expectedTarget: mapping.lan
                }, signal);
                if (signal.aborted || leaving) return;
                const status = ["reachable", "unreachable", "timeout", "offline"].includes(data.status) ? data.status : "error";
                label.textContent = t(status === "offline" ? "clientOffline" : status);
                label.className = status === "reachable" ? "positive" : "negative";
                if (data.checkedAt) {
                    time.textContent = t("checkedAt") + " " + new Date(data.checkedAt).toLocaleString(document.documentElement.lang);
                    time.hidden = false;
                }
            } catch (error) {
                if (signal.aborted || leaving) return;
                label.textContent = t(error.changed ? "configChanged" : "error");
                label.className = "negative";
            } finally {
                if (!signal.aborted && !leaving) check.disabled = false;
            }
        });
        row.append(result, check);
        return row;
    }

    function portLabel(entry) {
        if (entry.reason === "configured") return entry.proxyName?.trim() ? entry.proxyName : t("configured");
        if (entry.reason === "bind_failed") return t("port_in_use");
        return t(["free", "occupied"].includes(entry.status) ? entry.status : "unknown");
    }

    async function loadPorts(selectedProtocol, requestedPort, signal) {
        const page = await api("/config/ports/status", {protocol: selectedProtocol, port: requestedPort}, signal);
        if (signal.aborted || leaving) return;
        anchor = page.start;
        messageText(message);
        content.append(portGrid(page, (entry, label) => showPort(entry, label, selectedProtocol), changePage));
    }

    function showPort(entry, label, selectedProtocol) {
        $("port-dialog-title").textContent = entry.port + " · " + selectedProtocol.toUpperCase();
        $("port-dialog-description").textContent = label;
        portDialog.showModal();
    }

    function portGrid(page, onPort, onPage) {
        const card = element("section", "card");
        const toolbar = element("div", "port-tools");
        const range = element("h2", "", t("portRange") + " " + page.rangeStart + "–" + page.rangeEnd);
        const legend = element("div", "legend");
        for (const status of ["free", "occupied", "unknown"]) {
            legend.append(element("span", "legend-item " + status, t(status)));
        }
        toolbar.append(range, legend);
        const grid = element("div", "port-grid");
        for (const entry of page.ports) {
            const status = ["free", "occupied"].includes(entry.status) ? entry.status : "unknown";
            const label = portLabel(entry);
            const tile = button(entry.port, "port-tile " + status);
            tile.setAttribute("aria-label", entry.port + " · " + label);
            tile.addEventListener("click", () => {
                onPort(entry, label);
            });
            grid.append(tile);
        }
        card.append(toolbar, grid);
        if (page.start > page.rangeStart || page.end < page.rangeEnd) {
            const pagination = element("div", "pagination");
            const previous = button(t("previous"));
            const next = button(t("next"));
            previous.disabled = page.start <= page.rangeStart;
            next.disabled = page.end >= page.rangeEnd;
            previous.addEventListener("click", () => onPage(page.start - 1));
            next.addEventListener("click", () => onPage(page.end + 1));
            pagination.append(previous, element("span", "code muted", page.start + "–" + page.end), next);
            card.append(pagination);
        }
        return card;
    }

    function changePage(port) {
        anchor = port;
        title.focus();
        refreshView();
    }

    function values(item) {
        return [Number(item.readBytes) || 0, Number(item.wroteBytes) || 0, Number(item.channels) || 0];
    }

    function bytesToSize(bytes) {
        const units = ["B", "KB", "MB", "GB", "TB", "PB"];
        const level = bytes > 0 ? Math.min(units.length - 1, Math.floor(Math.log10(bytes) / 3)) : 0;
        return numberFormat.format(bytes / Math.pow(1000, level)) + " " + units[level];
    }

    function metricCard(heading, totals) {
        const card = element("article", "card");
        card.append(element("h2", "", heading), facts("metric-values", [
            [t("inbound"), bytesToSize(totals[0])],
            [t("outbound"), bytesToSize(totals[1])],
            [t("connections"), numberFormat.format(totals[2])]
        ]));
        return card;
    }

    async function loadTraffic(signal) {
        const metrics = await api("/metrics/get", {}, signal);
        if (signal.aborted || leaving) return;
        messageText(message);
        const totals = metrics.reduce((sum, item) => values(item).map((value, index) => sum[index] + value), [0, 0, 0]);
        const summary = metricCard(t("total"), totals);
        summary.classList.add("summary-card");
        content.append(summary);
        if (!metrics.length) {
            content.append(element("p", "message", t("trafficEmpty")));
            return;
        }
        const cards = cardList();
        for (const item of metrics.slice().sort((first, second) => first.port - second.port)) {
            cards.append(metricCard(t("publicPort") + " " + item.port, values(item)));
        }
    }


    function action(label, handler, tone = "") {
        const control = button(t(label), "mobile-button " + tone);
        control.addEventListener("click", handler);
        return control;
    }

    function editorField(name, label, input) {
        const field = element("div", "config-field");
        const caption = element("label", "", t(label));
        input.id = "config-" + name;
        input.name = name;
        caption.htmlFor = input.id;
        field.append(caption, input);
        return field;
    }

    function textInput(value, options = {}) {
        return Object.assign(element("input"), {
            type: "text",
            autocomplete: "off",
            required: true,
            value: value || ""
        }, options);
    }

    function openEditor(snapshot, titleKey, fields, change, describe, deleting = false) {
        editor = {snapshot, change, describe, scope: new AbortController(), saving: false};
        $("config-title").textContent = t(titleKey);
        configFields.replaceChildren(...fields);
        configSubmit.textContent = t(deleting ? "remove" : "save");
        configSubmit.classList.toggle("primary-button", !deleting);
        configSubmit.classList.toggle("danger-button", deleting);
        configSubmit.disabled = !snapshot.revision;
        configReload.hidden = Boolean(snapshot.revision);
        configReload.disabled = false;
        configCancel.disabled = false;
        messageText(configMessage, snapshot.revision ? "" : t("versionConflict"), !snapshot.revision);
        configDialog.showModal();
    }

    function findClient(clients, selected) {
        return clients.find(client => client.clientKey === selected.clientKey);
    }

    function findTunnel(client, selected) {
        return client?.proxyMappings?.find(mapping => mapping.inetPort === selected.inetPort);
    }

    function editClient(snapshot, selected) {
        const name = textInput(selected?.name);
        const secret = textInput("", {
            type: "password",
            autocomplete: "new-password",
            required: !selected,
            placeholder: selected ? t("keepSecret") : ""
        });
        const keyField = editorField("key", "clientSecret", secret);
        const keyActions = element("div", "field-actions");
        function showSecret(visible) {
            secret.type = visible ? "text" : "password";
            visibility.textContent = t(visible ? "hideKey" : "showKey");
            visibility.setAttribute("aria-pressed", String(visible));
        }
        const visibility = action("showKey", () => showSecret(secret.type === "password"));
        visibility.setAttribute("aria-pressed", "false");
        keyActions.append(action("generateKey", () => {
            const bytes = crypto.getRandomValues(new Uint8Array(16));
            secret.value = Array.from(bytes, value => value.toString(16).padStart(2, "0")).join("");
            showSecret(true);
            secret.focus();
        }), visibility);
        keyField.append(keyActions);
        if (selected) keyField.append(element("p", "muted", t("keyWarning")));

        openEditor(snapshot, selected ? "editClient" : "addClient", [
            editorField("name", "clientName", name), keyField
        ], clients => {
            const client = selected ? findClient(clients, selected) : {proxyMappings: []};
            const currentName = name.value.trim();
            const key = secret.value.trim() || (selected ? client.clientKey : "");
            if (!currentName || !key) throw new Error(t("requiredField"));
            client.name = currentName;
            client.clientKey = key;
            if (!selected) clients.push(client);
            return selected ? client : null;
        }, clients => {
            if (!selected) return "";
            const client = findClient(clients, selected);
            return client ? t("clientName") + " · " + (client.name || t("unnamedClient")) : null;
        });
    }

    function deleteClient(snapshot, selected) {
        const prompt = element("p");
        function describe(clients) {
            const client = findClient(clients, selected);
            if (!client) return null;
            const summary = (client.name || t("unnamedClient")) + " · " + t("removeClientPrompt")
                + " " + (client.proxyMappings || []).length;
            prompt.textContent = summary;
            return "";
        }
        describe(snapshot.data);
        openEditor(snapshot, "deleteClient", [prompt], clients => {
            clients.splice(clients.indexOf(findClient(clients, selected)), 1);
            return null;
        }, describe, true);
    }

    function validTarget(value) {
        const match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3}):(\d{1,5})$/.exec(value);
        return match && match.slice(1, 5).every(octet => Number(octet) <= 255)
            && Number(match[5]) > 0 && Number(match[5]) <= 65535;
    }

    function tunnelSummary(mapping) {
        return [mapping.name || t("unnamedTunnel"), tunnelProtocol(mapping).toUpperCase(), mapping.inetPort, mapping.lan].join(" · ");
    }

    function editTunnel(snapshot, selected, existing) {
        const name = textInput(existing?.name);
        const protocolSelect = element("select");
        for (const value of ["tcp", "udp"]) {
            const option = element("option", "", value.toUpperCase());
            option.value = value;
            protocolSelect.append(option);
        }
        protocolSelect.value = existing ? tunnelProtocol(existing) : "tcp";
        const port = textInput(existing?.inetPort, {className: "code", inputMode: "numeric", maxLength: 5});
        const target = textInput(existing?.lan, {className: "code", placeholder: "127.0.0.1:8080"});
        const portField = editorField("port", "publicPort", port);
        const portActions = element("div", "field-actions");
        const portFeedback = element("p", "muted");
        portFeedback.setAttribute("role", "status");
        portFeedback.hidden = true;
        let generation;
        function cancelGeneration() {
            if (generation) generation.abort();
            messageText(portFeedback);
        }
        const choose = action("choosePort", () => {
            cancelGeneration();
            choosePort(protocolSelect.value, port);
        });
        const generate = action("generatePort", async () => {
            const current = editor;
            const request = new AbortController();
            generation = request;
            generate.disabled = true;
            messageText(portFeedback, t("loading"));
            try {
                const data = await api("/config/ports/status", {protocol: protocolSelect.value, random: true}, request.signal);
                if (editor !== current || request.signal.aborted || leaving) return;
                if (Number.isInteger(data.port)) {
                    port.value = data.port;
                    port.focus();
                    messageText(portFeedback);
                } else {
                    messageText(portFeedback, t("noFreePort"), true);
                }
            } catch (error) {
                if (editor === current && !request.signal.aborted && !leaving) messageText(portFeedback, t("loadFailed"), true);
            } finally {
                generation = null;
                if (editor === current) generate.disabled = current.saving;
            }
        });
        portActions.append(choose, generate);
        portField.append(portActions, portFeedback);
        openEditor(snapshot, existing ? "editTunnel" : "addTunnel", [
            editorField("name", "tunnelName", name), editorField("protocol", "protocol", protocolSelect),
            portField, editorField("target", "target", target)
        ], clients => {
            cancelGeneration();
            const publicPort = port.value.trim();
            const backend = target.value.trim();
            const mapping = {name: name.value.trim(), protocol: protocolSelect.value, inetPort: Number(publicPort), lan: backend};
            if (!mapping.name) throw new Error(t("requiredField"));
            if (!/^\d{1,5}$/.test(publicPort) || mapping.inetPort < 1 || mapping.inetPort > 65535) {
                throw new Error(t("invalidPort"));
            }
            if (!validTarget(backend) && backend !== existing?.lan) throw new Error(t("invalidTarget"));
            const client = findClient(clients, selected);
            client.proxyMappings ||= [];
            if (existing) Object.assign(findTunnel(client, existing), mapping);
            else client.proxyMappings.push(mapping);
            return client;
        }, clients => {
            const client = findClient(clients, selected);
            if (!client) return null;
            if (!existing) return t("clientName") + " · " + client.name;
            const current = findTunnel(client, existing);
            return current ? tunnelSummary(current) : null;
        });
        editor.scope.signal.addEventListener("abort", cancelGeneration, {once: true});
        port.addEventListener("input", cancelGeneration);
        protocolSelect.addEventListener("change", cancelGeneration);
    }

    function deleteTunnel(snapshot, selected, existing) {
        const prompt = element("p");
        function describe(clients) {
            const mapping = findTunnel(findClient(clients, selected), existing);
            if (!mapping) return null;
            prompt.textContent = t("removeTunnelPrompt") + " " + tunnelSummary(mapping);
            return "";
        }
        describe(snapshot.data);
        openEditor(snapshot, "deleteTunnel", [prompt], clients => {
            const client = findClient(clients, selected);
            client.proxyMappings.splice(client.proxyMappings.indexOf(findTunnel(client, existing)), 1);
            return client;
        }, describe, true);
    }

    function choosePort(protocol, input) {
        $("picker-title").textContent = t("choosePort") + " · " + protocol.toUpperCase();
        picker.showModal();
        async function loadPage(port) {
            if (pickerRequest) pickerRequest.abort();
            pickerRequest = new AbortController();
            const signal = pickerRequest.signal;
            pickerContent.replaceChildren();
            messageText(pickerMessage, t("loading"));
            try {
                const page = await api("/config/ports/status", {protocol, port}, signal);
                if (signal.aborted || !picker.open || leaving) return;
                messageText(pickerMessage, t("pickerHelp"));
                pickerContent.append(portGrid(page, (entry, label) => {
                    if (entry.status === "free") {
                        input.value = entry.port;
                        picker.close();
                        input.focus();
                    } else {
                        showPort(entry, label, protocol);
                    }
                }, loadPage));
            } catch (error) {
                if (signal.aborted || !picker.open || leaving) return;
                messageText(pickerMessage, t("loadFailed"), true);
                pickerContent.append(action("refresh", () => loadPage(port)));
            }
        }
        loadPage(Number(input.value) || 0);
    }

    function setSaving(current, saving) {
        current.saving = saving;
        configSubmit.disabled = saving || !current.snapshot;
        configCancel.disabled = saving;
        configFields.querySelectorAll("input, select, button").forEach(control => { control.disabled = saving; });
    }

    configForm.addEventListener("submit", async event => {
        event.preventDefault();
        const current = editor;
        if (!current.snapshot || current.saving) return;
        const clients = JSON.parse(JSON.stringify(current.snapshot.data));
        let selected;
        try {
            selected = current.change(clients);
        } catch (error) {
            messageText(configMessage, error.message, true);
            return;
        }
        setSaving(current, true);
        messageText(configMessage);
        try {
            await api("/config/update", {revision: current.snapshot.revision, clients});
            if (leaving) return;
            configDialog.close();
            enter("clients", selected);
            messageText($("save-message"), t("saved"));
        } catch (error) {
            if (leaving) return;
            if (error.conflict) {
                current.snapshot = null;
                configReload.hidden = false;
                messageText(configMessage, t("versionConflict"), true);
                configReload.focus();
            } else {
                messageText(configMessage, error.detail || t("saveFailed"), true);
            }
        } finally {
            if (!leaving && configDialog.open) setSaving(current, false);
        }
    });

    configReload.addEventListener("click", async () => {
        const current = editor;
        configReload.disabled = true;
        try {
            const snapshot = await apiResponse("/config/detail", {}, current.scope.signal);
            if (editor !== current || !configDialog.open || leaving) return;
            const details = current.describe(snapshot.data);
            if (details === null) {
                messageText(configMessage, t("removedConfig"), true);
                return;
            }
            current.snapshot = snapshot;
            messageText(configMessage, [t("reviewConfig"), details].filter(Boolean).join("\n"));
            configReload.hidden = true;
            configSubmit.disabled = !snapshot.revision;
            configSubmit.focus();
        } catch (error) {
            if (editor === current && configDialog.open && !leaving) messageText(configMessage, t("loadFailed"), true);
        } finally {
            if (editor === current) configReload.disabled = false;
        }
    });
    configCancel.addEventListener("click", () => configDialog.close());
    configDialog.addEventListener("cancel", event => {
        if (editor.saving) event.preventDefault();
    });
    configDialog.addEventListener("close", () => {
        if (configDialog.open) return;
        editor.scope.abort();
        editor = null;
        configFields.replaceChildren();
    });
    $("picker-close").addEventListener("click", () => picker.close());
    picker.addEventListener("close", () => {
        if (picker.open) return;
        if (pickerRequest) pickerRequest.abort();
        pickerContent.replaceChildren();
    });

    function updateThemeButton() {
        const dark = document.documentElement.dataset.theme === "dark";
        theme.textContent = dark ? "☀" : "☾";
        theme.setAttribute("aria-label", t(dark ? "lightTheme" : "darkTheme"));
    }

    document.querySelectorAll("[data-label]").forEach(node => {
        node.textContent = t(node.dataset.label);
    });
    navigation.setAttribute("aria-label", t("navigation"));
    portControls.setAttribute("aria-label", t("protocol"));
    navigation.querySelectorAll("[data-view]").forEach(tab => {
        tab.addEventListener("click", () => {
            if (tab.dataset.view !== view || clientKey !== null) enter(tab.dataset.view);
        });
    });
    protocolButtons.forEach(tab => {
        tab.addEventListener("click", () => {
            if (tab.dataset.protocol === protocol) return;
            protocol = tab.dataset.protocol;
            anchor = 0;
            protocolButtons.forEach(item => item.setAttribute("aria-pressed", String(item === tab)));
            refreshView();
        });
    });
    back.addEventListener("click", () => enter("clients"));
    refresh.addEventListener("click", refreshView);
    updateThemeButton();
    theme.addEventListener("click", () => {
        toggleConsoleTheme();
        updateThemeButton();
    });
    logout.addEventListener("click", async () => {
        logout.disabled = true;
        messageText($("account-message"));
        try {
            await api("/logout", {});
            document.cookie = "token=;max-age=0;path=/;SameSite=Lax";
            signIn();
        } catch (error) {
            if (!leaving) messageText($("account-message"), t("logoutFailed"), true);
        } finally {
            if (!leaving) logout.disabled = false;
        }
    });

    setViewLabel(t("clients"), t("clientsDescription"));
    refreshView();
})();
