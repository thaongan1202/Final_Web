/** Chatbox hỗ trợ. Phần dùng chung (UteChat) được trang chat của nhân viên dùng lại. */
window.UteChat = (function () {
    async function api(url, options) {
        const opts = Object.assign({}, options);
        opts.headers = Object.assign({ 'Accept': 'application/json' }, getCsrfHeaders());
        if (opts.body) {
            opts.headers['Content-Type'] = 'application/json';
            opts.body = JSON.stringify(opts.body);
        }
        let response;
        try {
            response = await fetch(url, opts);
        } catch (e) {
            throw new Error('Mất kết nối, bạn thử gửi lại nhé.');
        }
        const body = await response.json().catch(function () { return null; });
        if (!response.ok || !body || !body.success) {
            throw new Error(body && body.message && response.status !== 403
                ? body.message : 'Phiên làm việc đã hết hạn, bạn tải lại trang rồi thử lại nhé.');
        }
        return body.data;
    }

    function element(tag, className, text) {
        const el = document.createElement(tag);
        if (className) el.className = className;
        if (text !== undefined) el.textContent = text;
        return el;
    }

    function formatTime(iso) {
        const date = new Date(iso);
        const sameDay = date.toDateString() === new Date().toDateString();
        return date.toLocaleString('vi-VN', sameDay
            ? { hour: '2-digit', minute: '2-digit' }
            : { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' });
    }

    /** Luôn dùng textContent nên nội dung người dùng gõ không thể chèn HTML. */
    function addMessage(log, text, mine, meta) {
        const wrap = element('div', 'ute-chat-msg' + (mine ? ' mine' : ''));
        wrap.appendChild(element('div', 'ute-chat-text', text));
        if (meta) wrap.appendChild(element('div', 'ute-chat-meta', meta));
        log.appendChild(wrap);
        log.scrollTop = log.scrollHeight;
        return wrap;
    }

    function setBadge(count) {
        document.querySelectorAll('[data-chat-badge]').forEach(function (badge) {
            badge.textContent = count > 99 ? '99+' : String(count);
            badge.classList.toggle('d-none', count <= 0);
        });
        document.querySelectorAll('[data-chat-badge-dot]').forEach(function (dot) {
            dot.classList.toggle('d-none', count <= 0);
        });
    }

    /** Gắn ô nhập: khóa nút khi đang gửi, giữ lại chữ đã gõ nếu gửi lỗi. */
    function bindForm(form, log, send) {
        const input = form.querySelector('input');
        const button = form.querySelector('button');
        form.addEventListener('submit', async function (e) {
            e.preventDefault();
            const text = input.value.trim();
            if (!text || button.disabled) return;
            button.disabled = true;
            input.value = '';
            log.querySelectorAll('.error').forEach(function (el) { el.remove(); });
            try {
                await send(text);
            } catch (err) {
                if (!input.value) input.value = text;
                addMessage(log, err.message, false).classList.add('error');
            } finally {
                button.disabled = false;
                input.focus({ preventScroll: true });
            }
        });
    }

    return { api: api, element: element, formatTime: formatTime, addMessage: addMessage, setBadge: setBadge, bindForm: bindForm };
})();

document.addEventListener('DOMContentLoaded', function () {
    const chat = window.UteChat;

    if (document.getElementById('chatStaffLink')) {
        const refresh = function () {
            chat.api('/api/v1/admin/chat/unread-count').then(function (d) { chat.setBadge(d.unreadCount); }).catch(function () {});
        };
        refresh();
        document.addEventListener('ute:chat', function (e) {
            refresh();
            if (!e.detail.fromStaff && !document.getElementById('chatInbox')) {
                showToast('Tin nhắn từ ' + e.detail.senderName, e.detail.content, '/admin/chat');
            }
        });
        return;
    }

    const widget = document.getElementById('chatWidget');
    if (!widget) return;

    const toggle = document.getElementById('chatToggle');
    const panel = document.getElementById('chatPanel');
    const panes = { ai: document.getElementById('chatPaneAi'), staff: document.getElementById('chatPaneStaff') };
    const isAuthenticated = document.body.dataset.authenticated === 'true';
    let activeTab = 'ai';

    // ----- Trợ lý AI -----
    const aiLog = panes.ai.querySelector('[data-chat-log]');
    const aiForm = panes.ai.querySelector('[data-chat-form]');
    const suggest = panes.ai.querySelector('[data-chat-suggest]');
    const GREETING = 'Chào bạn! Mình là trợ lý AI của UTECommerce. Bạn cần tìm sản phẩm, voucher hay thông tin đơn hàng?';
    let aiLoaded = false;

    function showAiMessage(message) {
        const wrap = chat.addMessage(aiLog, message.content, message.fromUser);
        (message.products || []).forEach(function (p) {
            const link = chat.element('a', 'ute-chat-product');
            link.href = '/products/' + encodeURIComponent(p.slug);
            if (p.imageUrl) {
                const img = document.createElement('img');
                img.src = p.imageUrl;
                img.alt = '';
                link.appendChild(img);
            }
            const info = chat.element('span', '', p.name);
            info.appendChild(chat.element('b', '', p.price));
            link.appendChild(info);
            wrap.appendChild(link);
        });
        aiLog.scrollTop = aiLog.scrollHeight;
    }

    async function loadAi() {
        if (aiLoaded) return;
        aiLoaded = true;
        chat.addMessage(aiLog, GREETING, false);
        try {
            (await chat.api('/api/v1/chat/ai')).forEach(showAiMessage);
        } catch (e) { /* chưa tải được lịch sử thì vẫn hỏi mới được */ }
    }

    chat.bindForm(aiForm, aiLog, async function (text) {
        const mine = chat.addMessage(aiLog, text, true);
        const typing = chat.addMessage(aiLog, 'Đang trả lời...', false);
        try {
            const answer = await chat.api('/api/v1/chat/ai', { method: 'POST', body: { content: text } });
            typing.remove();
            showAiMessage(answer);
        } catch (err) {
            typing.remove();
            mine.remove();
            throw err;
        }
    });
    suggest.addEventListener('click', function (e) {
        const button = e.target.closest('button');
        if (!button) return;
        aiForm.querySelector('input').value = button.textContent;
        aiForm.requestSubmit();
    });
    document.getElementById('chatAiReset').addEventListener('click', function () {
        chat.api('/api/v1/chat/ai', { method: 'DELETE' }).then(function () {
            aiLog.replaceChildren();
            chat.addMessage(aiLog, GREETING, false);
        }).catch(function (err) { chat.addMessage(aiLog, err.message, false).classList.add('error'); });
    });

    // ----- Nhân viên -----
    const staffLog = panes.staff.querySelector('[data-chat-log]');
    let lastId = 0;
    let loadingStaff = null;

    function showStaffMessage(m) {
        if (m.id <= lastId) return;
        if (!lastId) staffLog.replaceChildren();
        lastId = m.id;
        chat.addMessage(staffLog, m.content, !m.fromStaff,
            (m.fromStaff ? m.senderName + ' · ' : '') + chat.formatTime(m.createdAt));
    }

    function staffVisible() {
        return !panel.hidden && activeTab === 'staff' && !document.hidden;
    }

    /** Luôn tải từ server theo id nên tin không trùng và không sót, kể cả khi mất kết nối realtime. */
    function loadStaff() {
        if (!staffLog) return Promise.resolve();
        if (!loadingStaff) {
            loadingStaff = chat.api('/api/v1/chat/support/messages?afterId=' + lastId).then(function (messages) {
                messages.forEach(showStaffMessage);
                if (!lastId && !staffLog.children.length) {
                    chat.addMessage(staffLog, 'Chào bạn! Bạn để lại tin nhắn, nhân viên sẽ trả lời ngay tại đây.', false);
                }
                if (staffVisible()) {
                    chat.setBadge(0);
                    if (messages.some(function (m) { return m.fromStaff; })) {
                        return chat.api('/api/v1/chat/support/read', { method: 'POST' });
                    }
                }
            }).catch(function () {}).finally(function () { loadingStaff = null; });
        }
        return loadingStaff;
    }

    function refreshStaffBadge() {
        chat.api('/api/v1/chat/support/unread-count').then(function (d) { chat.setBadge(d.unreadCount); }).catch(function () {});
    }

    if (isAuthenticated && staffLog) {
        chat.bindForm(panes.staff.querySelector('[data-chat-form]'), staffLog, async function (text) {
            await chat.api('/api/v1/chat/support/messages', { method: 'POST', body: { content: text } });
            await loadingStaff;
            await loadStaff();
        });
        refreshStaffBadge();
        document.addEventListener('ute:chat', async function () {
            if (!staffVisible()) return refreshStaffBadge();
            await loadingStaff;
            loadStaff();
        });
        setInterval(function () { if (staffVisible()) loadStaff(); }, 10000);
        document.addEventListener('visibilitychange', function () { if (staffVisible()) loadStaff(); });
    }

    // ----- Mở, đóng, đổi tab -----
    function selectTab(name) {
        activeTab = name;
        widget.querySelectorAll('[data-chat-tab]').forEach(function (tab) {
            tab.setAttribute('aria-selected', String(tab.dataset.chatTab === name));
        });
        panes.ai.hidden = name !== 'ai';
        panes.staff.hidden = name !== 'staff';
        if (name === 'ai') loadAi(); else if (isAuthenticated) loadStaff();
        const input = panes[name].querySelector('input');
        if (input) input.focus({ preventScroll: true });
    }

    function setOpen(open) {
        panel.hidden = !open;
        toggle.setAttribute('aria-expanded', String(open));
        toggle.querySelector('i').className = open ? 'bi bi-chevron-down' : 'bi bi-chat-dots-fill';
        if (open) selectTab(activeTab); else toggle.focus();
    }

    toggle.addEventListener('click', function () {
        const unread = !toggle.querySelector('[data-chat-badge]').classList.contains('d-none');
        if (panel.hidden && unread) activeTab = 'staff';
        setOpen(panel.hidden);
    });
    document.getElementById('chatClose').addEventListener('click', function () { setOpen(false); });
    panel.addEventListener('keydown', function (e) { if (e.key === 'Escape') setOpen(false); });
    widget.querySelectorAll('[data-chat-tab]').forEach(function (tab) {
        tab.addEventListener('click', function () { selectTab(tab.dataset.chatTab); });
    });
});
