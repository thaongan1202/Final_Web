/**
 * UTECommerce Main JavaScript - Realtime STOMP Notifications & UI Utilities
 */
document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll("[data-toggle-password]").forEach(function (button) {
        button.addEventListener("click", function () {
            const input = document.getElementById(button.dataset.togglePassword);
            if (!input) return;
            const reveal = input.type === "password";
            input.type = reveal ? "text" : "password";
            button.setAttribute("aria-label", reveal ? "Ẩn mật khẩu" : "Hiện mật khẩu");
            const icon = button.querySelector("i");
            if (icon) icon.className = reveal ? "bi bi-eye-slash" : "bi bi-eye";
        });
    });

    // Initialize Bootstrap tooltips
    const tooltipTriggerList = [].slice.call(document.querySelectorAll('[data-bs-toggle="tooltip"]'));
    tooltipTriggerList.map(function (tooltipTriggerEl) {
        return new bootstrap.Tooltip(tooltipTriggerEl);
    });

    const isAuthenticated = document.body.dataset.authenticated === "true";
    const isAdmin = document.body.dataset.isAdmin === "true";

    if (isAuthenticated) {
        initNotificationCenter(isAdmin);
        connectWebSocket(isAdmin);
    }
});

function getCsrfHeaders() {
    const token = document.querySelector('meta[name="_csrf"]')?.getAttribute('content');
    const headerName = document.querySelector('meta[name="_csrf_header"]')?.getAttribute('content');
    const headers = {};
    if (token && headerName) {
        headers[headerName] = token;
    }
    return headers;
}

function getNotificationApiBase(isAdmin) {
    return isAdmin ? '/api/v1/admin/notifications' : '/api/v1/notifications';
}

function initNotificationCenter(isAdmin) {
    const apiBase = getNotificationApiBase(isAdmin);
    loadUnreadCount(apiBase);

    const toggleEl = document.getElementById('notifDropdownToggle');
    if (toggleEl) {
        toggleEl.addEventListener('show.bs.dropdown', function () {
            loadRecentNotifications(apiBase);
        });
    }

    const markAllBtn = document.getElementById('markAllNotifReadBtn');
    if (markAllBtn) {
        markAllBtn.addEventListener('click', function (e) {
            e.preventDefault();
            e.stopPropagation();
            fetch(apiBase + '/read-all', {
                method: 'POST',
                headers: getCsrfHeaders()
            }).then(function (res) {
                if (res.ok) {
                    updateBadge(0);
                    loadRecentNotifications(apiBase);
                }
            }).catch(function () {});
        });
    }
}

function loadUnreadCount(apiBase) {
    fetch(apiBase + '/unread-count')
        .then(function (res) { return res.ok ? res.json() : null; })
        .then(function (body) {
            if (body && body.success && body.data) {
                updateBadge(body.data.unreadCount || 0);
            }
        })
        .catch(function () {});
}

function loadRecentNotifications(apiBase) {
    const listEl = document.getElementById('notifDropdownList');
    if (!listEl) return;

    fetch(apiBase + '?page=0&size=8')
        .then(function (res) { return res.ok ? res.json() : null; })
        .then(function (body) {
            listEl.innerHTML = '';
            const items = body && body.success && body.data && body.data.content ? body.data.content : [];
            if (items.length === 0) {
                const empty = document.createElement('div');
                empty.className = 'text-center text-muted small py-3 px-3';
                empty.textContent = 'Chưa có thông báo nào.';
                listEl.appendChild(empty);
                return;
            }
            items.forEach(function (item) {
                listEl.appendChild(buildNotificationItem(item, apiBase));
            });
        })
        .catch(function () {
            listEl.innerHTML = '<div class="text-center text-muted small py-3">Không thể tải thông báo.</div>';
        });
}

function buildNotificationItem(item, apiBase) {
    const a = document.createElement('a');
    a.href = item.referenceUrl || '#';
    a.className = 'dropdown-item py-2 px-3 border-bottom text-wrap' + (item.read ? '' : ' bg-primary-subtle');

    const titleRow = document.createElement('div');
    titleRow.className = 'd-flex justify-content-between align-items-start gap-2';

    const titleEl = document.createElement('div');
    titleEl.className = 'fw-semibold small text-dark';
    titleEl.textContent = item.title || 'Thông báo';
    titleRow.appendChild(titleEl);

    if (!item.read) {
        const dot = document.createElement('span');
        dot.className = 'badge bg-primary rounded-pill';
        dot.style.fontSize = '0.6rem';
        dot.textContent = 'Mới';
        titleRow.appendChild(dot);
    }

    const msgEl = document.createElement('div');
    msgEl.className = 'small text-muted mt-1';
    msgEl.textContent = item.message || '';

    a.appendChild(titleRow);
    a.appendChild(msgEl);

    a.addEventListener('click', function (e) {
        if (!item.read && item.id) {
            e.preventDefault();
            fetch(apiBase + '/' + item.id + '/read', {
                method: 'POST',
                headers: getCsrfHeaders()
            }).finally(function () {
                if (item.referenceUrl) {
                    window.location.href = item.referenceUrl;
                } else {
                    loadUnreadCount(apiBase);
                    loadRecentNotifications(apiBase);
                }
            });
        }
    });

    return a;
}

function updateBadge(count) {
    const badge = document.getElementById('notifBadge');
    if (!badge) return;
    const safeCount = Math.max(0, Number(count) || 0);
    badge.dataset.count = String(safeCount);
    if (safeCount > 0) {
        badge.textContent = safeCount > 99 ? '99+' : String(safeCount);
        badge.classList.remove('d-none');
    } else {
        badge.textContent = '0';
        badge.classList.add('d-none');
    }
}

function incrementBadge() {
    const badge = document.getElementById('notifBadge');
    if (!badge) return;
    const current = Number(badge.dataset.count || 0);
    updateBadge(current + 1);
}

function connectWebSocket(isAdmin) {
    if (typeof SockJS === 'undefined' || typeof Stomp === 'undefined') {
        return;
    }
    try {
        const socket = new SockJS('/ws-utecommerce');
        const stompClient = Stomp.over(socket);
        stompClient.debug = null;

        stompClient.connect({}, function () {
            // Private authenticated user queue (resolved by principal on server)
            stompClient.subscribe('/user/queue/notifications', function (frame) {
                handleIncomingNotification(frame.body);
            });

            // Admin operational topic (protected by StompAuthorizationInterceptor requiring ROLE_ADMIN)
            if (isAdmin) {
                stompClient.subscribe('/topic/admin/notifications', function (frame) {
                    handleIncomingNotification(frame.body);
                });
            }
        }, function () {
            // Silent reconnect fallback - notifications remain safely persisted in DB
        });
    } catch (e) {
        console.warn("WebSocket initialization skipped:", e);
    }
}

function handleIncomingNotification(rawBody) {
    try {
        const payload = JSON.parse(rawBody);
        showToast(payload.title || 'Thông báo mới', payload.message || '', payload.referenceUrl || null);
        incrementBadge();
    } catch (e) {
        showToast('Thông báo UTECommerce', rawBody, null);
        incrementBadge();
    }
}

function showToast(title, message, linkUrl) {
    const toastEl = document.getElementById('liveToast');
    const toastTitleEl = document.getElementById('toastTitle');
    const toastMsgEl = document.getElementById('toastMessage');
    const toastLinkEl = document.getElementById('toastLink');
    if (toastEl && toastMsgEl) {
        if (toastTitleEl) {
            toastTitleEl.textContent = title || 'Thông báo UTECommerce';
        }
        toastMsgEl.textContent = message || '';
        if (toastLinkEl) {
            if (linkUrl) {
                toastLinkEl.href = linkUrl;
                toastLinkEl.classList.remove('d-none');
            } else {
                toastLinkEl.classList.add('d-none');
            }
        }
        const toast = new bootstrap.Toast(toastEl, { delay: 6000 });
        toast.show();
    }
}

// ===== Password Visibility Toggle & Brief Character Peek =====
document.addEventListener('DOMContentLoaded', function () {
    document.querySelectorAll('[data-toggle-password]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const targetId = btn.getAttribute('data-toggle-password');
            const input = targetId ? document.getElementById(targetId) : null;
            if (!input) return;

            const icon = btn.querySelector('i');
            if (input.type === 'password') {
                input.type = 'text';
                if (icon) {
                    icon.classList.remove('bi-eye');
                    icon.classList.add('bi-eye-slash');
                }
                btn.setAttribute('aria-label', 'Ẩn mật khẩu');
            } else {
                input.type = 'password';
                if (icon) {
                    icon.classList.remove('bi-eye-slash');
                    icon.classList.add('bi-eye');
                }
                btn.setAttribute('aria-label', 'Hiện mật khẩu');
            }
        });
    });

    // Mobile-style brief character peek (750ms) when typing in masked password fields
    document.querySelectorAll('input[type="password"]').forEach(function (input) {
        const container = input.closest('.input-group') || input.parentElement;
        if (!container) return;

        let peekTimer = null;
        const badge = document.createElement('div');
        badge.className = 'small text-primary mt-1 d-none';
        badge.style.fontSize = '0.78rem';
        container.insertAdjacentElement('afterend', badge);

        input.addEventListener('input', function (e) {
            if (input.type !== 'password') {
                badge.classList.add('d-none');
                return;
            }
            if (e.inputType === 'insertText' && e.data) {
                badge.textContent = 'Ký tự vừa nhập: "' + e.data + '"';
                badge.classList.remove('d-none');
                clearTimeout(peekTimer);
                peekTimer = setTimeout(function () {
                    badge.classList.add('d-none');
                }, 750);
            }
        });

        input.addEventListener('blur', function () {
            clearTimeout(peekTimer);
            badge.classList.add('d-none');
        });
    });
});
