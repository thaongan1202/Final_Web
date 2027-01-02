/** Trang chat của nhân viên: danh sách khách bên trái, hội thoại bên phải. */
document.addEventListener('DOMContentLoaded', function () {
    const chat = window.UteChat;
    const list = document.getElementById('inboxList');
    const log = document.getElementById('inboxLog');
    const title = document.getElementById('inboxTitle');
    const form = document.getElementById('inboxForm');
    const base = '/api/v1/admin/chat';
    let currentId = null;
    let lastId = 0;

    async function loadList() {
        let conversations;
        try {
            conversations = await chat.api(base + '/conversations');
        } catch (e) {
            return;
        }
        list.replaceChildren();
        if (!conversations.length) {
            list.appendChild(chat.element('div', 'ute-inbox-empty', 'Chưa có khách nào nhắn tin.'));
        }
        conversations.forEach(function (c) {
            const item = chat.element('button', 'ute-inbox-item');
            item.type = 'button';
            item.classList.toggle('active', c.id === currentId);
            item.classList.toggle('unread', c.unreadCount > 0);
            const row = chat.element('div', 'ute-inbox-row');
            row.appendChild(chat.element('span', 'ute-inbox-name', c.customerName));
            row.appendChild(chat.element('time', '', chat.formatTime(c.lastMessageAt)));
            const preview = chat.element('div', 'ute-inbox-row');
            preview.appendChild(chat.element('span', 'ute-inbox-preview', c.lastMessagePreview));
            if (c.unreadCount > 0) preview.appendChild(chat.element('span', 'badge bg-danger rounded-pill', String(c.unreadCount)));
            item.append(row, preview);
            item.addEventListener('click', function () { open(c); });
            list.appendChild(item);
        });
    }

    async function loadMessages() {
        const id = currentId;
        if (!id) return;
        const messages = await chat.api(base + '/conversations/' + id + '/messages?afterId=' + lastId);
        if (id !== currentId) return; // nhân viên đã bấm sang khách khác trong lúc chờ
        messages.forEach(function (m) {
            if (m.id <= lastId) return;
            lastId = m.id;
            chat.addMessage(log, m.content, m.fromStaff, (m.fromStaff ? m.senderName + ' · ' : '') + chat.formatTime(m.createdAt));
        });
        if (!document.hidden && messages.some(function (m) { return !m.fromStaff; })) {
            await chat.api(base + '/conversations/' + id + '/read', { method: 'POST' });
        }
    }

    async function refresh() {
        await loadMessages().catch(function () {});
        await loadList();
        chat.api(base + '/unread-count').then(function (d) { chat.setBadge(d.unreadCount); }).catch(function () {});
    }

    function open(conversation) {
        currentId = conversation.id;
        lastId = 0;
        log.replaceChildren();
        document.getElementById('inboxEmpty').hidden = true;
        title.hidden = log.hidden = form.hidden = false;
        title.querySelector('[data-name]').textContent = conversation.customerName;
        title.querySelector('[data-email]').textContent = conversation.customerEmail;
        form.querySelector('input').value = '';
        form.querySelector('input').focus({ preventScroll: true });
        refresh();
    }

    chat.bindForm(form, log, async function (text) {
        await chat.api(base + '/conversations/' + currentId + '/messages', { method: 'POST', body: { content: text } });
        await refresh();
    });
    document.addEventListener('ute:chat', refresh);
    document.addEventListener('visibilitychange', function () { if (!document.hidden) refresh(); });
    setInterval(function () { if (!document.hidden) refresh(); }, 15000);
    loadList();
});
