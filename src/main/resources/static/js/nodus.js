(function () {
    "use strict";

    var THEME_KEY = "nodus-theme";

    function applyTheme(theme) {
        var resolved = theme === "dark" ? "dark" : "light";
        document.documentElement.setAttribute("data-theme", resolved);
        if (document.body) {
            document.body.setAttribute("data-theme", resolved);
        }
        var btn = document.getElementById("theme-toggle");
        if (btn) {
            var labelText = resolved === "dark" ? "Tema: Gelap" : "Tema: Terang";
            var labelEl = btn.querySelector("[data-theme-label]");
            if (labelEl) {
                labelEl.textContent = labelText;
            } else {
                btn.textContent = labelText;
            }
            btn.setAttribute("aria-pressed", resolved === "dark" ? "true" : "false");
        }
    }

    function initTheme() {
        var btn = document.getElementById("theme-toggle");
        if (!btn) {
            applyTheme("light");
            return;
        }
        var saved = null;
        try {
            saved = window.localStorage.getItem(THEME_KEY);
        } catch (err) {
            saved = null;
        }
        applyTheme(saved || "light");

        btn.addEventListener("click", function () {
            var current = document.documentElement.getAttribute("data-theme") || "light";
            var next = current === "dark" ? "light" : "dark";
            applyTheme(next);
            try {
                window.localStorage.setItem(THEME_KEY, next);
            } catch (err) {
                // Ignore storage restrictions in private browsing modes.
            }
        });
    }

    function initDrawer() {
        var toggle = document.getElementById("drawer-toggle");
        var closeBtn = document.getElementById("drawer-close");
        var sidebar = document.getElementById("sidebar-nav");
        var backdrop = document.getElementById("drawer-backdrop");
        if (!toggle || !sidebar) {
            return;
        }

        function setOpen(isOpen) {
            sidebar.classList.toggle("is-open", isOpen);
            sidebar.setAttribute("data-open", isOpen ? "true" : "false");
            if (backdrop) {
                backdrop.classList.toggle("is-open", isOpen);
            }
            toggle.setAttribute("aria-expanded", isOpen ? "true" : "false");
            if (!isOpen) {
                toggle.focus();
            } else if (closeBtn) {
                closeBtn.focus();
            }
        }

        toggle.addEventListener("click", function () {
            var expanded = toggle.getAttribute("aria-expanded") === "true";
            setOpen(!expanded);
        });

        if (closeBtn) {
            closeBtn.addEventListener("click", function () {
                setOpen(false);
            });
        }

        if (backdrop) {
            backdrop.addEventListener("click", function () {
                setOpen(false);
            });
        }

        document.addEventListener("keydown", function (event) {
            if (event.key === "Escape" && sidebar.classList.contains("is-open")) {
                setOpen(false);
            }
        });
    }

    function initDemoFill() {
        var fillButtons = document.querySelectorAll("[data-fill-demo]");
        if (!fillButtons.length) {
            return;
        }
        fillButtons.forEach(function (fillBtn) {
            fillBtn.addEventListener("click", function () {
                var emailInput = document.getElementById("login-email");
                var passInput = document.getElementById("login-password");
                var demoEmail = fillBtn.getAttribute("data-demo-email") || "arman@nodus.local";
                var demoPass = fillBtn.getAttribute("data-demo-password") || "";
                if (emailInput) {
                    emailInput.value = demoEmail;
                }
                if (passInput) {
                    passInput.value = demoPass;
                }
                if (emailInput) {
                    emailInput.focus();
                }
            });
        });
    }

    function initPasswordToggle() {
        var toggleBtn = document.querySelector("[data-toggle-password]");
        if (!toggleBtn) {
            return;
        }
        toggleBtn.addEventListener("click", function () {
            var targetId = toggleBtn.getAttribute("data-toggle-password");
            var input = targetId ? document.getElementById(targetId) : null;
            if (!input) {
                return;
            }
            var showing = input.type === "text";
            input.type = showing ? "password" : "text";
            toggleBtn.setAttribute("aria-pressed", showing ? "false" : "true");
            toggleBtn.setAttribute("aria-label", showing ? "Tampilkan password" : "Sembunyikan password");
        });
    }

    function initCopyMarkdown() {
        document.querySelectorAll("[data-copy-target]").forEach(function (btn) {
            btn.addEventListener("click", function () {
                var targetId = btn.getAttribute("data-copy-target");
                var targetEl = targetId ? document.getElementById(targetId) : null;
                if (!targetEl || !navigator.clipboard) {
                    return;
                }
                var original = btn.textContent;
                navigator.clipboard.writeText(targetEl.textContent || "").then(function () {
                    btn.classList.add("is-copied");
                    btn.textContent = "Tersalin";
                    window.setTimeout(function () {
                        btn.classList.remove("is-copied");
                        btn.textContent = original;
                    }, 1600);
                }).catch(function () {
                    // Ignore clipboard permission errors.
                });
            });
        });
    }

    function initEditorToggles() {
        document.querySelectorAll("[data-toggle-editor]").forEach(function (btn) {
            btn.addEventListener("click", function () {
                var panelId = btn.getAttribute("data-toggle-editor");
                var panel = panelId ? document.getElementById(panelId) : null;
                if (!panel) {
                    return;
                }
                var willOpen = panel.hasAttribute("hidden");
                if (willOpen) {
                    panel.removeAttribute("hidden");
                    var firstField = panel.querySelector("input:not([type='hidden']), textarea");
                    if (firstField) {
                        firstField.focus();
                    }
                } else {
                    panel.setAttribute("hidden", "");
                }
                document.querySelectorAll("[data-toggle-editor='" + panelId + "'][aria-expanded]").forEach(function (trigger) {
                    trigger.setAttribute("aria-expanded", willOpen ? "true" : "false");
                });
            });
        });
    }

    function initDeleteConfirm() {
        document.querySelectorAll("form[data-confirm]").forEach(function (form) {
            form.addEventListener("submit", function (event) {
                var msg = form.getAttribute("data-confirm");
                if (msg && !window.confirm(msg)) {
                    event.preventDefault();
                }
            });
        });
    }

    function setSafeHtml(container, htmlString) {
        if (!container) {
            return;
        }
        var parser = new DOMParser();
        var doc = parser.parseFromString(String(htmlString || ""), "text/html");
        doc.body.querySelectorAll("script, style, iframe, object, embed, base, meta, link").forEach(function (bad) {
            bad.remove();
        });
        doc.body.querySelectorAll("*").forEach(function (el) {
            Array.prototype.slice.call(el.attributes).forEach(function (attr) {
                var name = attr.name.toLowerCase();
                var val = (attr.value || "").trim().toLowerCase();
                if (name.indexOf("on") === 0 || ((name === "href" || name === "src" || name === "action") && (val.indexOf("javascript:") === 0 || val.indexOf("data:") === 0))) {
                    el.removeAttribute(attr.name);
                }
            });
        });
        var fragment = document.createDocumentFragment();
        while (doc.body.firstChild) {
            fragment.appendChild(document.adoptNode(doc.body.firstChild));
        }
        container.replaceChildren(fragment);
    }

    function initLiveSearch() {
        var form = document.querySelector("form[data-hx-search]");
        var target = document.getElementById("search-results-container");
        var indicator = document.getElementById("search-loading");
        if (!form || !target) {
            return;
        }

        var timer = null;

        function runSearch() {
            var params = new URLSearchParams(new FormData(form));
            var qVal = (params.get("q") || "").trim();
            if (qVal.length < 2) {
                return;
            }
            if (indicator) {
                indicator.classList.add("is-visible");
            }
            var searchUrl = new URL("/ui/search", window.location.origin);
            searchUrl.search = params.toString();
            fetch(searchUrl.toString(), {
                headers: { "HX-Request": "true" }
            })
                .then(function (res) {
                    if (!res.ok) {
                        throw new Error("HTTP " + res.status);
                    }
                    return res.text();
                })
                .then(function (html) {
                    setSafeHtml(target, html);
                })
                .catch(function () {
                    // Fallback: user can still submit the form normally.
                })
                .finally(function () {
                    if (indicator) {
                        indicator.classList.remove("is-visible");
                    }
                });
        }

        var qInput = form.querySelector("input[name='q']");
        var typeSelect = form.querySelector("select[name='type']");
        if (qInput) {
            qInput.addEventListener("input", function () {
                window.clearTimeout(timer);
                timer = window.setTimeout(runSearch, 260);
            });
        }
        if (typeSelect) {
            typeSelect.addEventListener("change", runSearch);
        }
    }

    function initSortableLists() {
        var lists = document.querySelectorAll("[data-sortable-list]");
        if (!lists.length) {
            return;
        }

        function pad2(num) {
            return num < 10 ? "0" + num : String(num);
        }

        function isInteractiveTarget(target) {
            return Boolean(target && target.closest("a, button, input, textarea, select, label, pre, code, [contenteditable='true'], .doc-md-rendered, .doc-inline-create, .book-edit-panel, .object-editor-panel"));
        }

        function extractErrorMessage(body, status) {
            if (body && typeof body.error === "string" && body.error.trim()) {
                return body.error;
            }
            if (body && body.error && typeof body.error.message === "string" && body.error.message.trim()) {
                return body.error.message;
            }
            return "Gagal menyimpan urutan (HTTP " + status + ")";
        }

        function getDragAfterElement(list, clientX, clientY) {
            var siblings = Array.prototype.slice.call(
                list.querySelectorAll(":scope > [data-sortable-item]:not(.is-dragging)")
            );
            if (list.classList.contains("doc-guide-grid")) {
                for (var i = 0; i < siblings.length; i++) {
                    var box = siblings[i].getBoundingClientRect();
                    if (clientY < box.top) {
                        return siblings[i];
                    }
                    if (clientY >= box.top && clientY <= box.bottom && clientX < box.left + box.width / 2) {
                        return siblings[i];
                    }
                }
                return null;
            }
            var closest = { offset: Number.NEGATIVE_INFINITY, element: null };
            siblings.forEach(function (child) {
                var box = child.getBoundingClientRect();
                var offset = clientY - box.top - box.height / 2;
                if (offset < 0 && offset > closest.offset) {
                    closest = { offset: offset, element: child };
                }
            });
            return closest.element;
        }

        lists.forEach(function (list) {
            var reorderUrl = list.getAttribute("data-reorder-url");
            var kind = list.getAttribute("data-reorder-kind") || "item";
            if (!reorderUrl) {
                return;
            }

            var statusEl = document.querySelector("[data-reorder-status='" + kind + "']");
            var defaultStatusText = statusEl ? statusEl.textContent : "";
            var statusTimer = null;
            var activePointerId = null;
            var candidateItem = null;
            var startX = 0;
            var startY = 0;
            var dragStarted = false;
            var dragging = null;
            var initialNodes = [];
            var initialIds = [];
            var startIndex = -1;
            var isSaving = false;

            function getItems() {
                return Array.prototype.slice.call(list.querySelectorAll(":scope > [data-sortable-item]"));
            }

            function getIds() {
                return getItems().map(function (el) {
                    return Number(el.getAttribute("data-item-id"));
                });
            }

            function sameOrder(a, b) {
                if (a.length !== b.length) {
                    return false;
                }
                for (var i = 0; i < a.length; i++) {
                    if (a[i] !== b[i]) {
                        return false;
                    }
                }
                return true;
            }

            function setStatus(message, state) {
                if (!statusEl) {
                    return;
                }
                window.clearTimeout(statusTimer);
                statusEl.textContent = message;
                statusEl.classList.remove("is-ok", "is-error");
                if (state === "ok") {
                    statusEl.classList.add("is-ok");
                    statusTimer = window.setTimeout(function () {
                        statusEl.textContent = defaultStatusText;
                        statusEl.classList.remove("is-ok");
                    }, 2400);
                } else if (state === "error") {
                    statusEl.classList.add("is-error");
                }
            }

            function syncPositionsAndControls() {
                var items = getItems();
                items.forEach(function (item, idx) {
                    if (kind === "book") {
                        var tile = item.querySelector(".index-tile");
                        if (tile) {
                            tile.textContent = pad2(idx + 1);
                        }
                    }

                    var upInput = item.querySelector("input[name='direction'][value='up']");
                    if (upInput && upInput.form) {
                        var upBtn = upInput.form.querySelector("button[type='submit']");
                        if (upBtn) {
                            upBtn.disabled = idx === 0;
                        }
                    }
                    var downInput = item.querySelector("input[name='direction'][value='down']");
                    if (downInput && downInput.form) {
                        var downBtn = downInput.form.querySelector("button[type='submit']");
                        if (downBtn) {
                            downBtn.disabled = idx === items.length - 1;
                        }
                    }
                });

                if (kind === "book") {
                    var sidebarList = document.querySelector("[data-sidebar-my-books]");
                    if (!sidebarList && items.length > 0) {
                        var firstNav = document.querySelector("#sidebar-nav [data-sidebar-book-id='" + items[0].getAttribute("data-item-id") + "']");
                        sidebarList = firstNav ? firstNav.parentElement : null;
                    }
                    if (sidebarList) {
                        items.forEach(function (item, idx) {
                            var id = item.getAttribute("data-item-id");
                            var navItem = sidebarList.querySelector("[data-sidebar-book-id='" + id + "']");
                            if (navItem) {
                                sidebarList.appendChild(navItem);
                                var badge = navItem.querySelector(".pos-badge");
                                if (badge) {
                                    badge.textContent = pad2(idx + 1) + ".";
                                }
                            }
                        });
                    }
                } else if (kind === "chapter") {
                    var sidebarChapters = document.querySelector("[data-sidebar-chapters]");
                    if (sidebarChapters) {
                        items.forEach(function (item) {
                            var chId = item.getAttribute("data-item-id");
                            var navCh = sidebarChapters.querySelector("[data-sidebar-chapter-id='" + chId + "']");
                            if (navCh) {
                                sidebarChapters.appendChild(navCh);
                            }
                        });
                    }
                    var outlineTree = document.querySelector("#right-outline .outline-tree");
                    if (outlineTree) {
                        items.forEach(function (item) {
                            var chId = item.getAttribute("data-item-id");
                            var link = outlineTree.querySelector("a[href='#chapter-" + chId + "']");
                            var li = link ? link.closest(".outline-chapter-item") : null;
                            if (li) {
                                outlineTree.appendChild(li);
                            }
                        });
                    }
                } else if (kind === "page") {
                    var rightOutline = document.getElementById("right-outline");
                    if (rightOutline) {
                        var pageParent = null;
                        items.forEach(function (item) {
                            var pgId = item.getAttribute("data-item-id");
                            var link = rightOutline.querySelector("a[href='#page-" + pgId + "']");
                            var li = link ? link.closest(".outline-page-item") : null;
                            if (li) {
                                pageParent = pageParent || li.parentElement;
                                if (pageParent) {
                                    pageParent.appendChild(li);
                                }
                            }
                        });
                    }
                } else if (kind === "object") {
                    var outlineRoot = document.getElementById("right-outline");
                    if (outlineRoot) {
                        var blockParent = null;
                        items.forEach(function (item) {
                            var objId = item.getAttribute("data-item-id");
                            var link = outlineRoot.querySelector("a[href='#block-" + objId + "']");
                            var li = link ? link.closest(".outline-block-item") : null;
                            if (li) {
                                blockParent = blockParent || li.parentElement;
                                if (blockParent) {
                                    blockParent.appendChild(li);
                                }
                            }
                        });
                    }
                }
            }

            function restoreOrder(nodes) {
                nodes.forEach(function (node) {
                    list.appendChild(node);
                });
                syncPositionsAndControls();
            }

            // Fallback to existing /move endpoints if an un-restarted local backend does not expose /reorder yet.
            function fallbackSequentialMoves(movedEl, fromIdx, toIdx) {
                var direction = toIdx < fromIdx ? "up" : "down";
                var steps = Math.abs(toIdx - fromIdx);
                var dirInput = movedEl.querySelector("input[name='direction'][value='" + direction + "']");
                var moveUrl = dirInput && dirInput.form ? dirInput.form.getAttribute("action") : null;
                if (!moveUrl && kind === "book") {
                    var itemId = movedEl.getAttribute("data-item-id");
                    if (itemId) {
                        moveUrl = "/ui/books/" + itemId + "/move";
                    }
                }
                if (!moveUrl || steps <= 0) {
                    return Promise.reject(new Error("Endpoint reorder belum aktif. Restart server Anda."));
                }
                var chain = Promise.resolve();
                for (var s = 0; s < steps; s++) {
                    chain = chain.then(function () {
                        return fetch(moveUrl, {
                            method: "POST",
                            credentials: "same-origin",
                            headers: { "Content-Type": "application/x-www-form-urlencoded" },
                            body: "direction=" + encodeURIComponent(direction)
                        }).then(function (r) {
                            if (!r.ok) {
                                throw new Error("Gagal menyimpan urutan (HTTP " + r.status + ")");
                            }
                        });
                    });
                }
                return chain;
            }

            function commitReorder(snapshotNodes, snapshotIds, movedEl, fromIdx) {
                var nextIds = getIds();
                if (sameOrder(snapshotIds, nextIds)) {
                    return;
                }
                var toIdx = getItems().indexOf(movedEl);
                isSaving = true;
                syncPositionsAndControls();
                setStatus("Menyimpan urutan...", "saving");

                fetch(reorderUrl, {
                    method: "POST",
                    credentials: "same-origin",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ ids: nextIds })
                })
                    .then(function (res) {
                        if (res.ok) {
                            setStatus("Urutan tersimpan", "ok");
                            return;
                        }
                        if (res.status === 404 || res.status === 405 || res.status === 500) {
                            return fallbackSequentialMoves(movedEl, fromIdx, toIdx).then(function () {
                                setStatus("Urutan tersimpan", "ok");
                            });
                        }
                        return res.json().catch(function () { return {}; }).then(function (body) {
                            throw new Error(extractErrorMessage(body, res.status));
                        });
                    })
                    .catch(function (err) {
                        restoreOrder(snapshotNodes);
                        setStatus(err.message || "Gagal menyimpan urutan", "error");
                    })
                    .finally(function () {
                        isSaving = false;
                    });
            }

            function positionDragged(clientX, clientY) {
                if (!dragging) {
                    return;
                }
                var afterEl = getDragAfterElement(list, clientX, clientY);
                if (afterEl === null) {
                    list.appendChild(dragging);
                } else if (afterEl !== dragging && afterEl.previousElementSibling !== dragging) {
                    list.insertBefore(dragging, afterEl);
                }
                syncPositionsAndControls();
            }

            // Prevent native HTML5 drag ghost from conflicting with unified pointer dragging.
            list.addEventListener("dragstart", function (event) {
                if (event.target.closest("[data-sortable-item]")) {
                    event.preventDefault();
                }
            });

            list.addEventListener("pointerdown", function (event) {
                if (isSaving || getItems().length < 2) {
                    return;
                }
                if (event.pointerType === "mouse" && event.button !== 0) {
                    return;
                }
                var item = event.target.closest("[data-sortable-item]");
                if (!item || item.parentElement !== list) {
                    return;
                }
                var onHandle = Boolean(event.target.closest(".drag-handle"));
                if (event.pointerType === "touch" && !onHandle) {
                    return;
                }
                if (!onHandle && isInteractiveTarget(event.target)) {
                    return;
                }

                event.stopPropagation();
                activePointerId = event.pointerId;
                candidateItem = item;
                startX = event.clientX;
                startY = event.clientY;
                dragStarted = false;

                if (onHandle) {
                    event.preventDefault();
                }
            });

            window.addEventListener("pointermove", function (event) {
                if (activePointerId === null || event.pointerId !== activePointerId || !candidateItem) {
                    return;
                }
                if (!dragStarted) {
                    if (Math.abs(event.clientY - startY) < 5 && Math.abs(event.clientX - startX) < 5) {
                        return;
                    }
                    dragStarted = true;
                    dragging = candidateItem;
                    initialNodes = getItems();
                    initialIds = getIds();
                    startIndex = initialNodes.indexOf(dragging);
                    dragging.classList.add("is-dragging");
                    document.body.classList.add("is-sorting");
                    if (window.getSelection) {
                        var sel = window.getSelection();
                        if (sel && sel.removeAllRanges) {
                            sel.removeAllRanges();
                        }
                    }
                }

                event.preventDefault();
                positionDragged(event.clientX, event.clientY);

                if (event.clientY < 72) {
                    window.scrollBy(0, -10);
                } else if (event.clientY > window.innerHeight - 72) {
                    window.scrollBy(0, 10);
                }
            });

            function finishPointerDrag(event) {
                if (activePointerId === null || event.pointerId !== activePointerId) {
                    return;
                }
                var wasDragging = dragStarted;
                var movedEl = dragging;
                var snapNodes = initialNodes;
                var snapIds = initialIds;
                var fromIdx = startIndex;

                activePointerId = null;
                candidateItem = null;
                dragStarted = false;
                startIndex = -1;
                document.body.classList.remove("is-sorting");

                if (movedEl) {
                    movedEl.classList.remove("is-dragging");
                    dragging = null;
                }

                if (wasDragging && movedEl) {
                    window.addEventListener("click", function suppressClick(clickEvent) {
                        clickEvent.preventDefault();
                        clickEvent.stopPropagation();
                    }, { capture: true, once: true });
                    commitReorder(snapNodes, snapIds, movedEl, fromIdx);
                }
            }

            window.addEventListener("pointerup", finishPointerDrag);
            window.addEventListener("pointercancel", finishPointerDrag);
        });
    }

    function initSearchShortcut() {
        var searchInput = document.getElementById("header-search-input");
        var kbd = document.querySelector(".header-search .search-kbd");
        var isApple = /Mac|iPhone|iPad|iPod/i.test(navigator.platform || navigator.userAgent || "");
        if (kbd) {
            kbd.textContent = isApple ? "\u2318K" : "Ctrl K";
        }
        if (!searchInput) {
            return;
        }
        document.addEventListener("keydown", function (event) {
            if ((event.ctrlKey || event.metaKey) && !event.shiftKey && !event.altKey && (event.key || "").toLowerCase() === "k") {
                event.preventDefault();
                searchInput.focus();
                searchInput.select();
            }
        });
    }

    function initCardSpotlight() {
        if (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
            return;
        }
        function bindSpotlight(root) {
            (root || document).querySelectorAll(".item-card, .object-card, .search-result-card, .demo-profile-btn").forEach(function (card) {
                if (card.dataset.spotlightBound === "1") {
                    return;
                }
                card.dataset.spotlightBound = "1";
                card.addEventListener("pointermove", function (event) {
                    var rect = card.getBoundingClientRect();
                    card.style.setProperty("--mx", (event.clientX - rect.left) + "px");
                    card.style.setProperty("--my", (event.clientY - rect.top) + "px");
                });
            });
        }
        bindSpotlight(document);
        document.body.addEventListener("htmx:afterSwap", function (event) {
            if (event.detail && event.detail.target) {
                bindSpotlight(event.detail.target);
            }
        });
    }

    function initInlineCreate() {
        document.querySelectorAll("[data-toggle-inline-create]").forEach(function (btn) {
            btn.addEventListener("click", function () {
                var targetId = btn.getAttribute("data-toggle-inline-create");
                var form = targetId ? document.getElementById(targetId) : null;
                if (!form) {
                    return;
                }
                var willOpen = form.hasAttribute("hidden");
                if (willOpen) {
                    form.removeAttribute("hidden");
                    var field = form.querySelector("input[type='text'], textarea");
                    if (field) {
                        field.focus();
                    }
                } else {
                    form.setAttribute("hidden", "");
                }
                btn.setAttribute("aria-expanded", willOpen ? "true" : "false");
            });
        });

        document.querySelectorAll(".doc-inline-create").forEach(function (form) {
            var formId = form.id;
            form.addEventListener("keydown", function (event) {
                if (event.key === "Escape") {
                    event.preventDefault();
                    form.setAttribute("hidden", "");
                    if (formId) {
                        document.querySelectorAll("[data-toggle-inline-create='" + formId + "']").forEach(function (trigger) {
                            trigger.setAttribute("aria-expanded", "false");
                            trigger.focus();
                        });
                    }
                } else if ((event.ctrlKey || event.metaKey) && event.key === "Enter" && event.target.tagName === "TEXTAREA") {
                    event.preventDefault();
                    if (form.requestSubmit) {
                        form.requestSubmit();
                    } else {
                        form.submit();
                    }
                }
            });
        });
    }

    function initInlineEditable() {
        document.querySelectorAll("[data-inline-edit]").forEach(function (el) {
            var mode = el.getAttribute("data-inline-edit");
            var saveUrl = el.getAttribute("data-save-url");
            var fieldName = el.getAttribute("data-field-name") || "title";
            var redirectTo = el.getAttribute("data-redirect-to");
            var bookId = el.getAttribute("data-book-id");
            var syncChapterId = el.getAttribute("data-sync-chapter-id");
            var syncPageTitle = el.getAttribute("data-sync-page-title") === "true";
            if (!saveUrl) {
                return;
            }

            var container = el.closest(".doc-block, .doc-page-entry, .doc-chapter-section, .doc-page-entry-head, .doc-section-header, .doc-guide-item, .doc-hero");
            var allowEmpty = el.getAttribute("data-allow-empty") === "true";
            var statusEl = container ? container.querySelector("[data-inline-status]") : null;
            var statusTimer = null;
            var originalText = "";

            function setInlineStatus(msg, state) {
                if (!statusEl) {
                    return;
                }
                window.clearTimeout(statusTimer);
                statusEl.textContent = msg;
                statusEl.classList.remove("is-ok", "is-error");
                if (state === "ok") {
                    statusEl.classList.add("is-ok");
                    statusTimer = window.setTimeout(function () {
                        statusEl.textContent = "";
                        statusEl.classList.remove("is-ok");
                    }, 2200);
                } else if (state === "error") {
                    statusEl.classList.add("is-error");
                }
            }

            function readValue() {
                if (mode === "multiline") {
                    return readMultilineRaw(el);
                }
                return (el.textContent || "").replace(/\s+/g, " ").trim();
            }

            el.addEventListener("focus", function () {
                originalText = readValue();
                el.dataset.cancelled = "";
                el.classList.add("is-editing");
            });

            el.addEventListener("paste", function (event) {
                if (!event.clipboardData) {
                    return;
                }
                event.preventDefault();
                var text = event.clipboardData.getData("text/plain") || "";
                if (mode === "single") {
                    text = text.replace(/[\r\n]+/g, " ");
                }
                document.execCommand("insertText", false, text);
            });

            el.addEventListener("keydown", function (event) {
                if (event.key === "Escape") {
                    event.preventDefault();
                    el.textContent = originalText;
                    el.dataset.cancelled = "1";
                    el.blur();
                    return;
                }
                if (mode === "single" && event.key === "Enter") {
                    event.preventDefault();
                    el.blur();
                } else if (mode === "multiline" && (event.ctrlKey || event.metaKey) && event.key === "Enter") {
                    event.preventDefault();
                    el.blur();
                }
            });

            el.addEventListener("blur", function () {
                el.classList.remove("is-editing");
                if (el.dataset.cancelled === "1") {
                    el.dataset.cancelled = "";
                    return;
                }
                var nextValue = readValue();
                if (!allowEmpty && !nextValue.trim()) {
                    el.textContent = originalText;
                    setInlineStatus("Teks tidak boleh kosong", "error");
                    return;
                }
                if (allowEmpty && !nextValue.trim()) {
                    nextValue = "";
                    el.textContent = "";
                }
                if (nextValue === originalText) {
                    return;
                }
                if (mode === "single") {
                    el.textContent = nextValue;
                }

                setInlineStatus("Menyimpan...", "saving");
                var params = new URLSearchParams();
                params.set(fieldName, nextValue);
                if (redirectTo) {
                    params.set("redirectTo", redirectTo);
                }
                if (bookId) {
                    params.set("bookId", bookId);
                }

                fetch(saveUrl, {
                    method: "POST",
                    credentials: "same-origin",
                    headers: { "Content-Type": "application/x-www-form-urlencoded" },
                    body: params.toString()
                })
                    .then(function (res) {
                        if (!res.ok) {
                            throw new Error("HTTP " + res.status);
                        }
                        originalText = nextValue;
                        setInlineStatus("Tersimpan", "ok");
                        if (syncChapterId) {
                            var navTitle = document.querySelector("[data-sidebar-chapter-id='" + syncChapterId + "'] .nav-sublink-title");
                            if (navTitle) {
                                navTitle.textContent = nextValue;
                            }
                            if (el.tagName === "H1") {
                                var crumb = document.querySelector(".breadcrumb-current");
                                if (crumb) {
                                    crumb.textContent = nextValue;
                                }
                            }
                        }
                        if (syncPageTitle) {
                            var pageCrumb = document.querySelector(".breadcrumb-current");
                            if (pageCrumb) {
                                pageCrumb.textContent = nextValue;
                            }
                        }
                    })
                    .catch(function () {
                        el.textContent = originalText;
                        setInlineStatus("Gagal menyimpan", "error");
                    });
            });
        });
    }

    function initSidebarTree() {
        function setPanelOpen(btn, panel, isOpen) {
            panel.classList.toggle("is-open", isOpen);
            panel.setAttribute("aria-hidden", isOpen ? "false" : "true");
            if (isOpen) {
                panel.removeAttribute("inert");
            } else {
                panel.setAttribute("inert", "");
            }
            btn.setAttribute("aria-expanded", isOpen ? "true" : "false");
        }

        document.querySelectorAll("[data-tree-toggle]").forEach(function (btn) {
            btn.addEventListener("click", function () {
                var targetId = btn.getAttribute("data-tree-toggle");
                var panel = targetId ? document.getElementById(targetId) : null;
                if (!panel) {
                    return;
                }
                var willOpen = !panel.classList.contains("is-open");
                if (willOpen) {
                    var selector = null;
                    if (targetId.indexOf("sidebar-book-") === 0) {
                        selector = "[data-tree-toggle^='sidebar-book-']";
                    } else if (targetId.indexOf("sidebar-chapter-") === 0) {
                        selector = "[data-tree-toggle^='sidebar-chapter-']";
                    }
                    if (selector) {
                        document.querySelectorAll(selector).forEach(function (otherBtn) {
                            if (otherBtn === btn) {
                                return;
                            }
                            var otherId = otherBtn.getAttribute("data-tree-toggle");
                            var otherPanel = otherId ? document.getElementById(otherId) : null;
                            if (otherPanel) {
                                setPanelOpen(otherBtn, otherPanel, false);
                            }
                        });
                    }
                }
                setPanelOpen(btn, panel, willOpen);
            });
        });
    }

    function initComposeModes() {
        document.querySelectorAll("[data-compose-form]").forEach(function (form) {
            var textarea = form.querySelector("textarea[name='contentMd']");
            var toolbar = form.querySelector("[data-md-toolbar]");
            var modeButtons = form.querySelectorAll("[data-compose-mode]");
            if (!textarea || !modeButtons.length) {
                return;
            }

            function applyMode(mode) {
                var isMarkdown = mode === "markdown";
                modeButtons.forEach(function (btn) {
                    var active = btn.getAttribute("data-compose-mode") === mode;
                    btn.classList.toggle("is-active", active);
                    btn.setAttribute("aria-pressed", active ? "true" : "false");
                });
                textarea.classList.toggle("is-prose-mode", !isMarkdown);
                textarea.placeholder = isMarkdown
                    ? "Tulis konten Markdown (# Judul, **tebal**, `kode`, - daftar)... (Ctrl+Enter untuk simpan, Esc untuk batal)"
                    : "Tulis teks biasa atau catatan dokumentasi... (Ctrl+Enter untuk simpan, Esc untuk batal)";
                if (toolbar) {
                    if (isMarkdown) {
                        toolbar.removeAttribute("hidden");
                    } else {
                        toolbar.setAttribute("hidden", "");
                    }
                }
            }

            modeButtons.forEach(function (btn) {
                btn.addEventListener("click", function () {
                    applyMode(btn.getAttribute("data-compose-mode"));
                    textarea.focus();
                });
            });

            form.querySelectorAll("[data-md-insert]").forEach(function (toolBtn) {
                toolBtn.addEventListener("click", function () {
                    var prefix = toolBtn.getAttribute("data-md-insert") || "";
                    var start = textarea.selectionStart || 0;
                    var end = textarea.selectionEnd || 0;
                    var val = textarea.value;
                    textarea.value = val.slice(0, start) + prefix + val.slice(end);
                    textarea.focus();
                    textarea.setSelectionRange(start + prefix.length, start + prefix.length);
                });
            });

            form.querySelectorAll("[data-md-wrap]").forEach(function (toolBtn) {
                toolBtn.addEventListener("click", function () {
                    var wrap = toolBtn.getAttribute("data-md-wrap") || "";
                    var start = textarea.selectionStart || 0;
                    var end = textarea.selectionEnd || 0;
                    var val = textarea.value;
                    var selected = val.slice(start, end) || "teks";
                    textarea.value = val.slice(0, start) + wrap + selected + wrap + val.slice(end);
                    textarea.focus();
                    textarea.setSelectionRange(start + wrap.length, start + wrap.length + selected.length);
                });
            });

            form.querySelectorAll("[data-md-codeblock]").forEach(function (toolBtn) {
                toolBtn.addEventListener("click", function () {
                    var start = textarea.selectionStart || 0;
                    var end = textarea.selectionEnd || 0;
                    var val = textarea.value;
                    var selected = val.slice(start, end) || "tulis kode di sini";
                    var prefix = (start > 0 && val[start - 1] !== "\n" ? "\n" : "") + "```plaintext\n";
                    var suffix = "\n```\n";
                    textarea.value = val.slice(0, start) + prefix + selected + suffix + val.slice(end);
                    textarea.focus();
                    textarea.setSelectionRange(start + prefix.length, start + prefix.length + selected.length);
                });
            });
        });
    }

    function escapeHtml(str) {
        return String(str)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function looksLikeMarkdown(raw) {
        return /(^|\n)\s*(#{1,6}\s|[-*+]\s|\d+\.\s|>\s|```|---+\s*$|\*\*\*+\s*$)|`[^`]+`|\*\*[^*]+\*\*|\[[^\]]+\]\((https?:\/\/|\/)[^)]+\)/.test(raw || "");
    }

    function renderInlineMarkdown(escaped) {
        var html = escaped.replace(/`([^`]+)`/g, function (_m, code) {
            var trimmed = code.trim();
            if (/^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(trimmed)) {
                return "<code class=\"md-color-code\"><span class=\"md-color-swatch\" style=\"background-color:" + trimmed + "\" aria-hidden=\"true\"></span>" + code + "</code>";
            }
            return "<code>" + code + "</code>";
        });
        html = html.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
        html = html.replace(/(^|[^*])\*([^*\n]+)\*/g, "$1<em>$2</em>");
        html = html.replace(/\[([^\]]+)\]\(((?:https?:\/\/|\/)[^)\s]+)\)/g, function (_m, label, url) {
            return "<a href=\"" + url + "\" target=\"_blank\" rel=\"noopener noreferrer\">" + label + "</a>";
        });
        return html;
    }

    function renderTextOrMarkdown(raw) {
        var text = String(raw || "").replace(/\r\n/g, "\n");
        var lines = text.split("\n");
        var out = [];
        var i = 0;

        while (i < lines.length) {
            var line = lines[i];

            if (/^\s*```/.test(line)) {
                var lang = (line.replace(/^\s*```/, "").trim() || "PLAINTEXT").toUpperCase();
                var codeLines = [];
                i++;
                while (i < lines.length && !/^\s*```/.test(lines[i])) {
                    codeLines.push(lines[i]);
                    i++;
                }
                i++;
                out.push(
                    "<div class=\"md-code-card\">" +
                        "<div class=\"md-code-header\">" +
                            "<span class=\"md-code-lang\">" + escapeHtml(lang) + "</span>" +
                            "<button type=\"button\" class=\"md-code-copy\" data-copy-code title=\"Salin kode\" aria-label=\"Salin kode\">" +
                                "<svg class=\"icon\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\">" +
                                    "<rect x=\"9\" y=\"9\" width=\"11\" height=\"11\" rx=\"2\"></rect>" +
                                    "<path d=\"M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1\"></path>" +
                                "</svg>" +
                            "</button>" +
                        "</div>" +
                        "<pre class=\"md-code-block\"><code>" + highlightCode(codeLines.join("\n"), lang) + "</code></pre>" +
                    "</div>"
                );
                continue;
            }

            if (/^\s*$/.test(line)) {
                i++;
                continue;
            }

            if (/^\s*(---+|\*\*\*+)\s*$/.test(line)) {
                out.push("<hr class=\"md-hr\">");
                i++;
                continue;
            }

            var headingMatch = line.match(/^\s*(#{1,4})\s+(.*)$/);
            if (headingMatch) {
                var level = Math.min(headingMatch[1].length + 1, 5);
                out.push("<h" + level + ">" + renderInlineMarkdown(escapeHtml(headingMatch[2])) + "</h" + level + ">");
                i++;
                continue;
            }

            if (/^\s*>\s?/.test(line)) {
                var quoteLines = [];
                while (i < lines.length && /^\s*>\s?/.test(lines[i])) {
                    quoteLines.push(renderInlineMarkdown(escapeHtml(lines[i].replace(/^\s*>\s?/, ""))));
                    i++;
                }
                out.push("<blockquote class=\"md-quote\">" + quoteLines.join("<br>") + "</blockquote>");
                continue;
            }

            if (/^\s*[-*+]\s+/.test(line)) {
                var ulItems = [];
                while (i < lines.length && /^\s*[-*+]\s+/.test(lines[i])) {
                    ulItems.push("<li>" + renderInlineMarkdown(escapeHtml(lines[i].replace(/^\s*[-*+]\s+/, ""))) + "</li>");
                    i++;
                }
                out.push("<ul>" + ulItems.join("") + "</ul>");
                continue;
            }

            if (/^\s*\d+\.\s+/.test(line)) {
                var olItems = [];
                while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
                    olItems.push("<li>" + renderInlineMarkdown(escapeHtml(lines[i].replace(/^\s*\d+\.\s+/, ""))) + "</li>");
                    i++;
                }
                out.push("<ol>" + olItems.join("") + "</ol>");
                continue;
            }

            var paraLines = [];
            while (
                i < lines.length &&
                !/^\s*$/.test(lines[i]) &&
                !/^\s*```/.test(lines[i]) &&
                !/^\s*(#{1,4})\s+/.test(lines[i]) &&
                !/^\s*>\s?/.test(lines[i]) &&
                !/^\s*[-*+]\s+/.test(lines[i]) &&
                !/^\s*\d+\.\s+/.test(lines[i]) &&
                !/^\s*(---+|\*\*\*+)\s*$/.test(lines[i])
            ) {
                paraLines.push(renderInlineMarkdown(escapeHtml(lines[i])));
                i++;
            }
            out.push("<p>" + paraLines.join("<br>") + "</p>");
        }

        return out.join("");
    }

    function highlightCode(raw, lang) {
        var escaped = escapeHtml(raw || "");
        var lowerLang = (lang || "").toLowerCase();
        if (lowerLang === "bash" || lowerLang === "sh" || lowerLang === "shell" || lowerLang === "powershell") {
            return escaped.split("\n").map(function (line) {
                if (/^\s*#/.test(line)) {
                    return "<span class=\"tok-cmt\">" + line + "</span>";
                }
                return line.replace(
                    /^(\s*)([a-zA-Z0-9._-]+)(.*)$/,
                    function (_, lead, cmd, rest) {
                        var styledRest = rest ? "<span class=\"tok-str\">" + rest + "</span>" : "";
                        return lead + "<span class=\"tok-kw\">" + cmd + "</span>" + styledRest;
                    }
                );
            }).join("\n");
        }
        var tokenRegex = /(\/\/[^\n]*|#[^\n]*|&quot;(?:\\.|[^&]|&(?!quot;))*?&quot;(?=\s*:)|&quot;(?:\\.|[^&]|&(?!quot;))*?&quot;|&#39;(?:\\.|[^&]|&(?!#39;))*?&#39;|\b(?:public|private|protected|class|interface|record|extends|implements|return|new|if|else|for|while|try|catch|throw|final|static|void|import|package|const|let|var|function|async|await|SELECT|FROM|WHERE|INSERT|INTO|VALUES|UPDATE|SET|DELETE|CREATE|ALTER|TABLE|INDEX|JOIN|ON|ORDER|BY|AND|OR|NOT|NULL|true|false|null)\b|\b\d+(?:\.\d+)?\b)/g;
        return escaped.replace(tokenRegex, function (match) {
            if (match.indexOf("//") === 0 || match.indexOf("#") === 0) {
                return "<span class=\"tok-cmt\">" + match + "</span>";
            }
            if (match.indexOf("&quot;") === 0) {
                if (lowerLang === "json" && escaped.indexOf(match + ":") !== -1) {
                    return "<span class=\"tok-key\">" + match + "</span>";
                }
                return "<span class=\"tok-str\">" + match + "</span>";
            }
            if (match.indexOf("&#39;") === 0) {
                return "<span class=\"tok-str\">" + match + "</span>";
            }
            if (/^\d/.test(match) || match === "true" || match === "false" || match === "null") {
                return "<span class=\"tok-num\">" + match + "</span>";
            }
            return "<span class=\"tok-kw\">" + match + "</span>";
        });
    }

    function readMultilineRaw(el) {
        if (!el) {
            return "";
        }
        var hasLineElements = Boolean(el.querySelector("br, div, p"));
        var raw = hasLineElements && !el.hidden
            ? (el.innerText || el.textContent || "")
            : (el.textContent || "");
        return raw.replace(/\r\n/g, "\n").replace(/\r/g, "\n");
    }

    function initMarkdownBlocks() {
        document.querySelectorAll(".doc-block").forEach(function (block) {
            var sourceEl = block.querySelector(".doc-markdown-body");
            if (!sourceEl) {
                return;
            }
            var badgeEl = block.querySelector("[data-block-badge]");
            var editable = sourceEl.getAttribute("contenteditable") === "true";

            var rendered = document.createElement("div");
            rendered.className = "doc-md-rendered" + (editable ? " is-editable-trigger" : "");
            if (editable) {
                rendered.setAttribute("tabindex", "0");
                rendered.setAttribute("role", "button");
                rendered.setAttribute("aria-label", "Edit blok konten Markdown");
                rendered.setAttribute("title", "Klik atau tekan Enter untuk mengedit Markdown (Ctrl+Enter atau klik luar untuk simpan, Esc untuk batal)");
            }
            sourceEl.insertAdjacentElement("afterend", rendered);

            function syncRendered() {
                var raw = readMultilineRaw(sourceEl);
                if (sourceEl.querySelector("br, div, p")) {
                    sourceEl.textContent = raw;
                }
                setSafeHtml(rendered, renderTextOrMarkdown(raw));
                if (badgeEl) {
                    badgeEl.textContent = looksLikeMarkdown(raw) ? "MARKDOWN" : "TEKS";
                }
            }

            syncRendered();
            sourceEl.setAttribute("hidden", "");

            rendered.addEventListener("click", function (event) {
                var copyBtn = event.target.closest("[data-copy-code]");
                if (copyBtn) {
                    event.stopPropagation();
                    var card = copyBtn.closest(".md-code-card");
                    var codeEl = card ? card.querySelector("code") : null;
                    if (!codeEl || !navigator.clipboard) {
                        return;
                    }
                    var originalNodes = Array.prototype.map.call(copyBtn.childNodes, function (n) {
                        return n.cloneNode(true);
                    });
                    navigator.clipboard.writeText(codeEl.textContent || "").then(function () {
                        copyBtn.classList.add("is-copied");
                        copyBtn.setAttribute("title", "Tersalin");
                        setSafeHtml(copyBtn, "<svg class=\"icon\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2.2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\"><polyline points=\"20 6 9 17 4 12\"></polyline></svg>");
                        window.setTimeout(function () {
                            copyBtn.classList.remove("is-copied");
                            copyBtn.setAttribute("title", "Salin kode");
                            copyBtn.replaceChildren.apply(copyBtn, originalNodes.map(function (n) {
                                return n.cloneNode(true);
                            }));
                        }, 1600);
                    }).catch(function () {
                        // Ignore clipboard errors.
                    });
                    return;
                }
                if (!editable || event.target.closest("a")) {
                    return;
                }
                rendered.setAttribute("hidden", "");
                sourceEl.removeAttribute("hidden");
                sourceEl.focus();
            });

            if (editable) {
                rendered.addEventListener("keydown", function (event) {
                    if (event.key === "Enter" || event.key === " ") {
                        event.preventDefault();
                        rendered.setAttribute("hidden", "");
                        sourceEl.removeAttribute("hidden");
                        sourceEl.focus();
                    }
                });

                sourceEl.addEventListener("blur", function () {
                    window.setTimeout(function () {
                        syncRendered();
                        sourceEl.setAttribute("hidden", "");
                        rendered.removeAttribute("hidden");
                    }, 0);
                });
            }
        });
    }

    function initProfileMenu() {
        var menu = document.querySelector("[data-profile-menu]");
        if (!menu) {
            return;
        }
        var trigger = menu.querySelector("[data-profile-toggle]");
        var dropdown = document.getElementById("profile-dropdown");
        if (!trigger || !dropdown) {
            return;
        }

        function setOpen(open) {
            trigger.setAttribute("aria-expanded", open ? "true" : "false");
            if (open) {
                dropdown.removeAttribute("hidden");
            } else {
                dropdown.setAttribute("hidden", "");
            }
        }

        trigger.addEventListener("click", function (event) {
            event.stopPropagation();
            var isOpen = trigger.getAttribute("aria-expanded") === "true";
            setOpen(!isOpen);
        });

        document.addEventListener("click", function (event) {
            if (trigger.getAttribute("aria-expanded") === "true" && !menu.contains(event.target)) {
                setOpen(false);
            }
        });

        document.addEventListener("keydown", function (event) {
            if (event.key === "Escape" && trigger.getAttribute("aria-expanded") === "true") {
                setOpen(false);
                trigger.focus();
            }
        });
    }

    function initRightOutline() {
        var outline = document.getElementById("right-outline");
        if (!outline) {
            return;
        }
        var links = Array.prototype.slice.call(outline.querySelectorAll("[data-outline-link]"));
        var toggleBtn = document.querySelector("[data-outline-toggle]");
        var closeBtn = outline.querySelector("[data-outline-close]");
        var backdrop = document.getElementById("outline-backdrop");

        function setDrawerOpen(open) {
            outline.classList.toggle("is-open", open);
            if (backdrop) {
                backdrop.classList.toggle("is-open", open);
            }
            if (toggleBtn) {
                toggleBtn.setAttribute("aria-expanded", open ? "true" : "false");
            }
        }

        if (toggleBtn) {
            toggleBtn.addEventListener("click", function () {
                setDrawerOpen(!outline.classList.contains("is-open"));
            });
        }
        if (closeBtn) {
            closeBtn.addEventListener("click", function () {
                setDrawerOpen(false);
            });
        }
        if (backdrop) {
            backdrop.addEventListener("click", function () {
                setDrawerOpen(false);
            });
        }
        document.addEventListener("keydown", function (event) {
            if (event.key === "Escape" && outline.classList.contains("is-open")) {
                setDrawerOpen(false);
            }
        });

        var targets = [];
        links.forEach(function (link) {
            var href = link.getAttribute("href") || "";
            if (href.charAt(0) === "#") {
                var target = document.getElementById(href.slice(1));
                if (target) {
                    targets.push({ link: link, target: target, href: href });
                }
            }
            link.addEventListener("click", function (event) {
                var h = link.getAttribute("href") || "";
                if (h.charAt(0) !== "#") {
                    return;
                }
                var el = document.getElementById(h.slice(1));
                if (!el) {
                    return;
                }
                event.preventDefault();
                el.scrollIntoView({ behavior: "smooth", block: "start" });
                if (window.history && window.history.replaceState) {
                    window.history.replaceState(null, "", h);
                }
                setActiveLink(link);
                setDrawerOpen(false);
            });
        });

        var activeLink = null;
        function setActiveLink(nextLink) {
            if (activeLink === nextLink) {
                return;
            }
            if (activeLink) {
                activeLink.classList.remove("is-active");
                activeLink.removeAttribute("aria-current");
            }
            activeLink = nextLink;
            if (activeLink) {
                activeLink.classList.add("is-active");
                activeLink.setAttribute("aria-current", "location");
            }
        }

        if (targets.length === 0) {
            return;
        }

        var ticking = false;
        function updateScrollSpy() {
            ticking = false;
            var threshold = 115;
            var current = targets[0];
            for (var i = 0; i < targets.length; i++) {
                var rect = targets[i].target.getBoundingClientRect();
                if (rect.top <= threshold) {
                    current = targets[i];
                } else {
                    break;
                }
            }
            setActiveLink(current ? current.link : null);
        }

        window.addEventListener("scroll", function () {
            if (!ticking) {
                ticking = true;
                window.requestAnimationFrame(updateScrollSpy);
            }
        }, { passive: true });
        updateScrollSpy();
    }

    document.addEventListener("DOMContentLoaded", function () {
        initProfileMenu();
        initRightOutline();
        initTheme();
        initDrawer();
        initSidebarTree();
        initComposeModes();
        initSearchShortcut();
        initDemoFill();
        initPasswordToggle();
        initCopyMarkdown();
        initEditorToggles();
        initInlineCreate();
        initInlineEditable();
        initMarkdownBlocks();
        initDeleteConfirm();
        initLiveSearch();
        initSortableLists();
    });
})();
