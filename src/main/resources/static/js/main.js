/**
 * UTECommerce Main JavaScript - UI Interactions, Countdown, Notifications & Password Toggle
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

    // Detect Full-Screen Hero on Homepage -> Enable Floating Transparent-to-Solid Navbar
    if (document.querySelector(".uq-fullscreen-hero")) {
        document.body.classList.add("has-fullscreen-hero");
    }

    // UNIQLO Full-Width Category Mega-Menu Drawer
    const megaTrigger = document.getElementById("uteMegaTrigger");
    const megaMenu = document.getElementById("uteMegaMenu");
    const megaClose = document.getElementById("uteMegaClose");
    const mainNav = document.getElementById("uteMainNavbar");
    if (megaTrigger && megaMenu && mainNav) {
        let closeTimer = null;
        const openMega = function () {
            clearTimeout(closeTimer);
            megaMenu.classList.add("show");
            mainNav.classList.add("mega-open");
            megaTrigger.setAttribute("aria-expanded", "true");
        };
        const closeMega = function () {
            megaMenu.classList.remove("show");
            mainNav.classList.remove("mega-open");
            megaTrigger.setAttribute("aria-expanded", "false");
        };
        const scheduleCloseMega = function (delayMs) {
            clearTimeout(closeTimer);
            closeTimer = setTimeout(closeMega, delayMs);
        };
        megaTrigger.addEventListener("click", function (e) {
            e.preventDefault();
            if (megaMenu.classList.contains("show")) closeMega(); else openMega();
        });
        megaTrigger.addEventListener("mouseenter", openMega);
        megaTrigger.addEventListener("mouseleave", function () {
            scheduleCloseMega(160);
        });
        megaMenu.addEventListener("mouseenter", function () { clearTimeout(closeTimer); });
        megaMenu.addEventListener("mouseleave", function () {
            scheduleCloseMega(160);
        });
        mainNav.addEventListener("mouseleave", function () {
            scheduleCloseMega(160);
        });
        mainNav.querySelectorAll(".nav-link:not(#uteMegaTrigger), #headerSearchInput").forEach(function (otherItem) {
            otherItem.addEventListener("mouseenter", closeMega);
        });
        if (megaClose) megaClose.addEventListener("click", closeMega);
        document.addEventListener("click", function (e) {
            if (megaMenu.classList.contains("show") && !megaMenu.contains(e.target) && !megaTrigger.contains(e.target)) {
                closeMega();
            }
        });
        document.addEventListener("keydown", function (e) {
            if (e.key === "Escape") closeMega();
        });
    }

    // Navbar scroll elevation, reading progress bar & Back-to-Top button
    const navbar = document.querySelector(".ute-navbar");
    const backToTopBtn = document.getElementById("uteBackToTop");
    const progressBar = document.getElementById("uteScrollProgress");
    const handleScroll = function () {
        const y = window.scrollY || window.pageYOffset || 0;
        if (navbar) navbar.classList.toggle("navbar-scrolled", y > 40);
        if (backToTopBtn) backToTopBtn.classList.toggle("show", y > 420);
        if (progressBar) {
            const docHeight = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
            const pct = Math.min(100, Math.max(0, (y / docHeight) * 100));
            progressBar.style.width = pct.toFixed(1) + "%";
        }
    };
    window.addEventListener("scroll", handleScroll, { passive: true });
    handleScroll();

    if (backToTopBtn) {
        backToTopBtn.addEventListener("click", function () {
            window.scrollTo({ top: 0, behavior: "smooth" });
        });
    }

    // Copy promo code chips cleanly with toast feedback
    document.querySelectorAll("[data-copy-promo]").forEach(function (chip) {
        chip.addEventListener("click", function () {
            const code = chip.getAttribute("data-copy-promo");
            if (!code) return;
            if (navigator.clipboard && navigator.clipboard.writeText) {
                navigator.clipboard.writeText(code).catch(function () {});
            }
            showToast("Đã sao chép mã ưu đãi!", "Nhập mã " + code + " ở bước Thanh toán để nhận giảm giá.", null);
        });
    });

    // Live Flash Sale countdown (ends at end of day)
    initFlashSaleCountdown();

    // Paint real fabric color swatches & interactive hover/click labels + live card image swap
    initColorSwatches();

    // Hero Carousel Play / Pause Toggle (UNIQLO style)
    initHeroPlayPause();

    // Animated Collection Lookbook Motion Banners (Auto Cross-Fade + Ken Burns + Pause/Play)
    initMotionBanners();

    // Quick-Look Modal (UNIQLO style preview without leaving page)
    initQuickViewModal();

    // Smart Search Suggestions Popover & Local Recent Searches
    initSearchPopover();

    // Image Zoom Lightbox Modal (for Product Detail & Review photos)
    initImageLightbox();

    // Instant Avatar Preview on Profile page
    initAvatarPreview();

    // Progressive Staggered Scroll-Reveal Animation ("Lướt xuống hiện dần từng sản phẩm")
    initScrollReveal();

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

function initFlashSaleCountdown() {
    const containers = Array.from(document.querySelectorAll("[data-countdown-end]"));
    if (!containers.length) return;

    function tickContainer(box) {
        const iso = box.getAttribute("data-countdown-end");
        const target = iso ? new Date(iso) : null;
        if (!target || Number.isNaN(target.getTime()) || box.dataset.countdownEnded) return;

        if (target.getTime() <= Date.now()) {
            box.dataset.countdownEnded = "true";
            const daysEl = box.querySelector("[data-countdown-days]");
            const row = daysEl ? daysEl.closest(".d-flex") : null;
            if (row) row.innerHTML = '<span class="fs-5 fw-bold">Ưu đãi đã kết thúc</span>';
            return;
        }

        const now = new Date();
        const diffSec = Math.max(0, Math.floor((target.getTime() - now.getTime()) / 1000));
        const d = Math.floor(diffSec / 86400);
        const h = Math.floor((diffSec % 86400) / 3600);
        const m = Math.floor((diffSec % 3600) / 60);
        const s = diffSec % 60;

        const dEl = box.querySelector("[data-countdown-days]");
        const hEl = box.querySelector("[data-countdown-hours]");
        const mEl = box.querySelector("[data-countdown-minutes]");
        const sEl = box.querySelector("[data-countdown-seconds]");
        if (dEl) dEl.textContent = String(d).padStart(2, "0");
        if (hEl) hEl.textContent = String(h).padStart(2, "0");
        if (mEl) mEl.textContent = String(m).padStart(2, "0");
        if (sEl) sEl.textContent = String(s).padStart(2, "0");
    }

    function tickAll() {
        containers.forEach(tickContainer);
    }
    tickAll();
    setInterval(tickAll, 1000);
}

function initMotionBanners() {
    document.querySelectorAll("[data-motion-banner]").forEach(function (banner) {
        const frames = Array.from(banner.querySelectorAll(".uq-motion-frame"));
        if (frames.length <= 1) return;

        const intervalMs = Math.max(2000, parseInt(banner.getAttribute("data-interval") || "3600", 10));
        let idx = 0;
        let paused = false;

        const nextFrame = function () {
            if (paused) return;
            frames[idx].classList.remove("is-active");
            idx = (idx + 1) % frames.length;
            frames[idx].classList.add("is-active");
        };

        let timer = setInterval(nextFrame, intervalMs);
        const toggleBtn = banner.querySelector(".js-motion-toggle");
        if (toggleBtn) {
            toggleBtn.addEventListener("click", function () {
                paused = !paused;
                const icon = toggleBtn.querySelector("i");
                if (paused) {
                    clearInterval(timer);
                    if (icon) icon.className = "bi bi-play-fill";
                    toggleBtn.setAttribute("aria-label", "Tiếp tục hiệu ứng");
                } else {
                    timer = setInterval(nextFrame, intervalMs);
                    if (icon) icon.className = "bi bi-pause-fill";
                    toggleBtn.setAttribute("aria-label", "Tạm dừng hiệu ứng");
                }
            });
        }
    });
}

function initHeroPlayPause() {
    const btn = document.getElementById("heroPlayPauseBtn");
    const carouselEl = document.getElementById("heroLookbook");
    if (!btn || !carouselEl || typeof bootstrap === "undefined") return;

    let paused = false;
    btn.addEventListener("click", function () {
        const instance = bootstrap.Carousel.getOrCreateInstance(carouselEl);
        paused = !paused;
        const icon = btn.querySelector("i");
        if (paused) {
            instance.pause();
            if (icon) icon.className = "bi bi-play-fill";
            btn.setAttribute("aria-label", "Tiếp tục trình chiếu");
            btn.setAttribute("title", "Tiếp tục trình chiếu");
        } else {
            instance.cycle();
            if (icon) icon.className = "bi bi-pause-fill";
            btn.setAttribute("aria-label", "Tạm dừng trình chiếu");
            btn.setAttribute("title", "Tạm dừng trình chiếu");
        }
    });
}

function mapVietnameseColorToHex(colorName) {
    if (!colorName) return "#9CA3AF";
    const key = colorName.toLowerCase();
    if (key.includes("đỏ đen")) return "#7F1D1D";
    if (key.includes("đỏ rượu")) return "#6B1228";
    if (key.includes("san hô")) return "#E85D56";
    if (key.includes("đen") && key.includes("xanh")) return "#1E293B";
    if (key.includes("đen")) return "#18181B";
    if (key.includes("trắng") && key.includes("kem")) return "#F5F0E6";
    if (key.includes("trắng")) return "#FFFFFF";
    if (key.includes("navy") || key.includes("xanh đậm")) return "#1E3A5F";
    if (key.includes("xanh dương")) return "#2563EB";
    if (key.includes("xanh nhạt")) return "#93C5FD";
    if (key.includes("rêu")) return "#4D5D3B";
    if (key.includes("bơ")) return "#A3B86C";
    if (key.includes("xanh")) return "#3B82F6";
    if (key.includes("xám đậm")) return "#4B5563";
    if (key.includes("xám")) return "#9CA3AF";
    if (key.includes("kem") || key.includes("be")) return "#E5DCCB";
    if (key.includes("nâu")) return "#78350F";
    if (key.includes("hồng")) return "#F4B6C2";
    if (key.includes("đỏ")) return "#DC2626";
    if (key.includes("vàng")) return "#F59E0B";
    return "#CBD5E1";
}

function initColorSwatches() {
    document.querySelectorAll(".uq-swatch-row").forEach(function (row) {
        const dotsByColor = new Map();
        const dots = Array.from(row.querySelectorAll("[data-swatch-color]"));
        dots.forEach(function (dot) {
            const colorName = (dot.getAttribute("data-swatch-color") || "").trim();
            const key = colorName.toLowerCase();
            if (!colorName) {
                dot.remove();
                return;
            }
            const img = (dot.getAttribute("data-swatch-image") || "").trim();
            if (!dotsByColor.has(key)) {
                dotsByColor.set(key, dot);
            } else {
                const kept = dotsByColor.get(key);
                if (!kept.getAttribute("data-swatch-image") && img) {
                    kept.setAttribute("data-swatch-image", img);
                }
                dot.remove();
            }
        });

        // Màu được đánh dấu sẵn phải là màu của ảnh bìa, nếu không khách thấy "Đen" mà ảnh lại là áo trắng
        const imageKey = function (url) {
            return (url || "").split("?")[0];
        };
        const cardEl = row.closest(".ute-product-card");
        const coverEl = cardEl && cardEl.querySelector(".uq-img-primary");
        const uniqueDots = Array.from(dotsByColor.values());
        const initialDot = uniqueDots.find(function (dot) {
            const img = dot.getAttribute("data-swatch-image");
            return img && coverEl && imageKey(img) === imageKey(coverEl.getAttribute("src"));
        }) || uniqueDots[0];
        uniqueDots.forEach(function (dot) {
            const colorName = (dot.getAttribute("data-swatch-color") || "").trim();
            dot.style.backgroundColor = mapVietnameseColorToHex(colorName);
            if (dot === initialDot) {
                dot.classList.add("active");
                const initialLabel = row.querySelector(".uq-swatch-label");
                if (initialLabel) initialLabel.textContent = colorName;
            }
            const activateSwatch = function (pinImage) {
                row.querySelectorAll(".uq-swatch-dot").forEach(function (d) {
                    d.classList.remove("active");
                });
                dot.classList.add("active");
                const label = row.querySelector(".uq-swatch-label");
                if (label) label.textContent = colorName;

                const targetImgUrl = (dot.getAttribute("data-swatch-image") || "").trim();
                if (!targetImgUrl) return;
                const card = row.closest(".ute-product-card");
                if (!card) return;
                const media = card.querySelector(".ute-card-media");
                const primaryImg = card.querySelector(".uq-img-primary");
                if (primaryImg && primaryImg.src !== targetImgUrl) {
                    primaryImg.classList.add("ute-img-swapping");
                    primaryImg.src = targetImgUrl;
                    primaryImg.onload = function () {
                        primaryImg.classList.remove("ute-img-swapping");
                    };
                    setTimeout(function () {
                        primaryImg.classList.remove("ute-img-swapping");
                    }, 260);
                }
                if (media && pinImage) {
                    media.classList.add("swatch-pinned");
                }
                const qvBtn = card.querySelector("[data-quick-view]");
                if (qvBtn) {
                    qvBtn.setAttribute("data-qv-image", targetImgUrl);
                }
            };
            dot.addEventListener("mouseenter", function () {
                activateSwatch(true);
            });
            dot.addEventListener("click", function (e) {
                e.preventDefault();
                e.stopPropagation();
                activateSwatch(true);
            });
        });
    });

    // Also tint small swatch dots inside product-detail color buttons
    document.querySelectorAll("[data-color-dot]").forEach(function (el) {
        el.style.backgroundColor = mapVietnameseColorToHex(el.getAttribute("data-color-dot") || "");
    });
}

function initQuickViewModal() {
    const modalEl = document.getElementById("uteQuickViewModal");
    if (!modalEl || typeof bootstrap === "undefined") return;
    const modal = new bootstrap.Modal(modalEl);

    document.addEventListener("click", function (e) {
        const trigger = e.target.closest("[data-quick-view]");
        if (!trigger) return;
        e.preventDefault();
        e.stopPropagation();

        const title = trigger.getAttribute("data-qv-title") || "Sản phẩm";
        const image = trigger.getAttribute("data-qv-image") || "";
        const price = trigger.getAttribute("data-qv-price") || "";
        const originalPrice = trigger.getAttribute("data-qv-original-price") || "";
        const store = trigger.getAttribute("data-qv-store") || "UTE Mall";
        const rating = trigger.getAttribute("data-qv-rating") || "";
        const desc = trigger.getAttribute("data-qv-desc") || "Thiết kế trẻ trung, chất liệu thoáng mát chuẩn gu sinh viên UTE.";
        const url = trigger.getAttribute("data-qv-url") || "/products";
        const colorsRaw = trigger.getAttribute("data-qv-colors") || "";
        const sizesRaw = trigger.getAttribute("data-qv-sizes") || "";

        document.getElementById("qvImage").src = image;
        document.getElementById("qvTitle").textContent = title;
        document.getElementById("qvStore").textContent = store;
        document.getElementById("qvPrice").textContent = price;
        document.getElementById("qvDesc").textContent = desc;
        document.getElementById("qvDetailLink").href = url;

        const ratingEl = document.getElementById("qvRating");
        ratingEl.textContent = rating ? "★ " + rating : "";

        const origEl = document.getElementById("qvOriginalPrice");
        if (originalPrice) {
            origEl.textContent = originalPrice;
            origEl.classList.remove("d-none");
        } else {
            origEl.classList.add("d-none");
        }

        const colorsWrap = document.getElementById("qvColorsWrap");
        const colorsBox = document.getElementById("qvColors");
        colorsBox.innerHTML = "";
        const uniqueColors = Array.from(new Set(colorsRaw.split("|").map(function (c) { return c.trim(); }).filter(Boolean)));
        if (uniqueColors.length > 0) {
            colorsWrap.classList.remove("d-none");
            uniqueColors.forEach(function (c) {
                const chip = document.createElement("span");
                chip.className = "badge bg-light text-dark border rounded-pill d-inline-flex align-items-center gap-1 px-2 py-1";
                const dot = document.createElement("span");
                dot.style.cssText = "width:12px;height:12px;border-radius:50%;border:1px solid rgba(0,0,0,0.2);display:inline-block;background:" + mapVietnameseColorToHex(c);
                chip.appendChild(dot);
                chip.appendChild(document.createTextNode(" " + c));
                colorsBox.appendChild(chip);
            });
        } else {
            colorsWrap.classList.add("d-none");
        }

        const sizesWrap = document.getElementById("qvSizesWrap");
        const sizesBox = document.getElementById("qvSizes");
        sizesBox.innerHTML = "";
        const uniqueSizes = Array.from(new Set(sizesRaw.split("|").map(function (s) { return s.trim(); }).filter(Boolean)));
        if (uniqueSizes.length > 0) {
            sizesWrap.classList.remove("d-none");
            uniqueSizes.forEach(function (s) {
                const badge = document.createElement("span");
                badge.className = "badge bg-white text-dark border px-2 py-1";
                badge.textContent = s;
                sizesBox.appendChild(badge);
            });
        } else {
            sizesWrap.classList.add("d-none");
        }

        modal.show();
    });
}

function initScrollReveal() {
    const targets = Array.from(document.querySelectorAll(".reveal-up, .reveal-stagger"));
    if (!targets.length || typeof IntersectionObserver === "undefined") return;

    document.documentElement.classList.add("js-reveal-ready");

    const observer = new IntersectionObserver(function (entries) {
        let batchIdx = 0;
        entries.forEach(function (entry) {
            if (entry.isIntersecting) {
                const el = entry.target;
                const delayMs = el.classList.contains("reveal-stagger") ? (batchIdx % 4) * 85 : 0;
                batchIdx++;
                el.style.transitionDelay = delayMs + "ms";
                el.classList.add("is-visible");
                observer.unobserve(el);
            }
        });
    }, { threshold: 0.08, rootMargin: "0px 0px -45px 0px" });

    targets.forEach(function (el) {
        const rect = el.getBoundingClientRect();
        if (rect.top < window.innerHeight * 0.85) {
            el.classList.add("is-visible");
        } else {
            observer.observe(el);
        }
    });
}

function initSearchPopover() {
    const input = document.getElementById("headerSearchInput");
    const popover = document.getElementById("headerSearchPopover");
    const form = document.getElementById("headerSearchForm");
    const recentWrap = document.getElementById("recentSearchesWrap");
    const recentList = document.getElementById("recentSearchesList");
    const clearBtn = document.getElementById("clearRecentSearches");
    if (!input || !popover || !form) return;

    const STORAGE_KEY = "ute_recent_searches";
    const loadRecent = function () {
        try {
            const parsed = JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]");
            return Array.isArray(parsed) ? parsed.slice(0, 6) : [];
        } catch (e) {
            return [];
        }
    };
    const saveRecent = function (term) {
        const clean = (term || "").trim();
        if (!clean) return;
        const existing = loadRecent().filter(function (t) { return t.toLowerCase() !== clean.toLowerCase(); });
        existing.unshift(clean);
        try {
            localStorage.setItem(STORAGE_KEY, JSON.stringify(existing.slice(0, 6)));
        } catch (e) {}
    };
    const renderRecent = function () {
        if (!recentWrap || !recentList) return;
        const items = loadRecent();
        recentList.innerHTML = "";
        if (!items.length) {
            recentWrap.classList.add("d-none");
            return;
        }
        recentWrap.classList.remove("d-none");
        items.forEach(function (term) {
            const btn = document.createElement("button");
            btn.type = "button";
            btn.className = "ute-search-chip";
            btn.innerHTML = '<i class="bi bi-clock-history"></i> ';
            btn.appendChild(document.createTextNode(term));
            btn.addEventListener("mousedown", function (e) {
                e.preventDefault();
                input.value = term;
                form.submit();
            });
            recentList.appendChild(btn);
        });
    };

    input.addEventListener("focus", function () {
        renderRecent();
        popover.classList.add("show");
    });

    document.addEventListener("click", function (e) {
        if (!form.contains(e.target)) {
            popover.classList.remove("show");
        }
    });

    form.addEventListener("submit", function () {
        saveRecent(input.value);
    });

    popover.querySelectorAll("[data-search-suggest]").forEach(function (chip) {
        chip.addEventListener("mousedown", function (e) {
            e.preventDefault();
            const kw = chip.getAttribute("data-search-suggest");
            if (kw) {
                input.value = kw;
                saveRecent(kw);
                form.submit();
            }
        });
    });

    if (clearBtn) {
        clearBtn.addEventListener("mousedown", function (e) {
            e.preventDefault();
            try { localStorage.removeItem(STORAGE_KEY); } catch (err) {}
            renderRecent();
        });
    }
}

function initImageLightbox() {
    const modalEl = document.getElementById("uteImageLightboxModal");
    const imgEl = document.getElementById("uteLightboxImg");
    const captionEl = document.getElementById("uteLightboxCaption");
    if (!modalEl || !imgEl || typeof bootstrap === "undefined") return;
    const modal = new bootstrap.Modal(modalEl);

    document.addEventListener("click", function (e) {
        const trigger = e.target.closest("[data-lightbox-src], #mainProductImage");
        if (!trigger) return;
        const src = trigger.getAttribute("data-lightbox-src") || trigger.getAttribute("src");
        if (!src) return;
        imgEl.src = src;
        if (captionEl) captionEl.textContent = trigger.getAttribute("alt") || "";
        modal.show();
    });
}

function initAvatarPreview() {
    const fileInput = document.getElementById("profileAvatarInput");
    const previewImg = document.getElementById("profileAvatarPreview");
    const placeholderIcon = document.getElementById("profileAvatarPlaceholder");
    if (!fileInput || !previewImg) return;

    fileInput.addEventListener("change", function () {
        const file = fileInput.files && fileInput.files[0];
        if (!file || !file.type.startsWith("image/")) return;
        const objectUrl = URL.createObjectURL(file);
        previewImg.src = objectUrl;
        previewImg.classList.remove("d-none");
        if (placeholderIcon) placeholderIcon.classList.add("d-none");
    });
}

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

            // Chatbox với nhân viên: chat.js và chat-admin.js lắng nghe sự kiện "ute:chat"
            const forwardChat = function (frame) {
                document.dispatchEvent(new CustomEvent('ute:chat', { detail: JSON.parse(frame.body) }));
            };
            stompClient.subscribe(isAdmin ? '/topic/admin/chat' : '/user/queue/chat', forwardChat);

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

// ===== Reason Dropdown & Password Eye Toggle =====
document.addEventListener('DOMContentLoaded', function () {

    // UNIQLO-Style Real-Time Password Strength Checklist
    initPasswordChecklists();

    // Reason Dropdown Picker with "Lý do khác" custom input (Cancel Order & Return Request)
    document.querySelectorAll('[data-reason-picker]').forEach(function (picker) {
        const select = picker.querySelector('[data-reason-select]');
        const customWrap = picker.querySelector('[data-reason-custom-wrap]');
        const customInput = picker.querySelector('[data-reason-custom]');
        const hiddenInput = picker.querySelector('[data-reason-value]');
        if (!select || !customWrap || !customInput || !hiddenInput) return;

        const minLen = parseInt(customInput.getAttribute('data-minlength') || '0', 10);

        const syncState = function (shouldFocus) {
            const isOther = select.value === '__OTHER__';
            if (isOther) {
                customWrap.classList.remove('d-none');
                customInput.required = true;
                if (minLen > 0) {
                    customInput.setAttribute('minlength', String(minLen));
                }
                hiddenInput.value = customInput.value.trim();
                if (shouldFocus) {
                    customInput.focus();
                }
            } else {
                customWrap.classList.add('d-none');
                customInput.required = false;
                customInput.removeAttribute('minlength');
                customInput.setCustomValidity('');
                hiddenInput.value = select.value;
            }
        };

        // Restore previous value if page reloaded after server validation error
        const initialVal = (hiddenInput.value || '').trim();
        if (initialVal) {
            const matchedOption = Array.from(select.options).find(function (opt) {
                return opt.value === initialVal && opt.value !== '__OTHER__';
            });
            if (matchedOption) {
                select.value = initialVal;
            } else {
                select.value = '__OTHER__';
                customInput.value = initialVal;
            }
        }
        syncState(false);

        select.addEventListener('change', function () {
            syncState(true);
        });

        customInput.addEventListener('input', function () {
            customInput.setCustomValidity('');
            if (select.value === '__OTHER__') {
                hiddenInput.value = customInput.value.trim();
            }
        });

        const form = picker.closest('form');
        if (form) {
            form.addEventListener('submit', function (e) {
                if (select.value === '__OTHER__') {
                    const trimmed = customInput.value.trim();
                    if (!trimmed) {
                        customInput.setCustomValidity('Vui lòng nhập lý do cụ thể của bạn.');
                        customInput.reportValidity();
                        e.preventDefault();
                        return;
                    }
                    if (minLen > 0 && trimmed.length < minLen) {
                        customInput.setCustomValidity('Vui lòng nhập lý do tối thiểu ' + minLen + ' ký tự.');
                        customInput.reportValidity();
                        e.preventDefault();
                        return;
                    }
                    hiddenInput.value = trimmed;
                } else {
                    hiddenInput.value = select.value;
                }
            }, true);
        }
    });
});

function initPasswordChecklists() {
    const allowedCharsetRegex = /^[A-Za-z0-9!"#$%&'()*+,\-./:;<=>?@\[\]^_`{|}~]+$/;

    document.querySelectorAll("[data-pwd-checklist]").forEach(function (checklist) {
        const pwdId = checklist.getAttribute("data-pwd-input");
        const confirmId = checklist.getAttribute("data-pwd-confirm");
        const pwdInput = pwdId ? document.getElementById(pwdId) : null;
        const confirmInput = confirmId ? document.getElementById(confirmId) : null;
        if (!pwdInput) return;

        const rules = {
            length: checklist.querySelector('[data-rule="length"]'),
            alnum: checklist.querySelector('[data-rule="alnum"]'),
            charset: checklist.querySelector('[data-rule="charset"]'),
            match: checklist.querySelector('[data-rule="match"]')
        };

        const setRuleState = function (el, state) {
            if (!el) return;
            el.classList.remove("is-valid", "is-invalid");
            const icon = el.querySelector(".ute-pwd-rule-icon");
            if (state === "valid") {
                el.classList.add("is-valid");
                if (icon) icon.className = "bi bi-check-circle ute-pwd-rule-icon";
            } else if (state === "invalid") {
                el.classList.add("is-invalid");
                if (icon) icon.className = "bi bi-x-circle ute-pwd-rule-icon";
            } else {
                if (icon) icon.className = "bi bi-check-circle ute-pwd-rule-icon";
            }
        };

        const evaluate = function (strictInvalid) {
            const val = pwdInput.value || "";
            const confirmVal = confirmInput ? (confirmInput.value || "") : "";
            const hasVal = val.length > 0;
            const hasConfirm = confirmVal.length > 0;
            const showErrors = hasVal || strictInvalid;

            const okLength = val.length >= 8 && val.length <= 20;
            const okAlnum = /[A-Za-z]/.test(val) && /[0-9]/.test(val);
            const okCharset = hasVal && allowedCharsetRegex.test(val);
            const okMatch = !confirmInput || (hasVal && hasConfirm && val === confirmVal);

            setRuleState(rules.length, okLength ? "valid" : (showErrors ? "invalid" : "idle"));
            setRuleState(rules.alnum, okAlnum ? "valid" : (showErrors ? "invalid" : "idle"));
            if (!hasVal) {
                setRuleState(rules.charset, strictInvalid ? "invalid" : "idle");
            } else {
                setRuleState(rules.charset, okCharset ? "valid" : "invalid");
            }
            if (rules.match && confirmInput) {
                if (!hasConfirm && !strictInvalid) {
                    setRuleState(rules.match, "idle");
                } else {
                    setRuleState(rules.match, okMatch ? "valid" : "invalid");
                }
            }

            return { okLength: okLength, okAlnum: okAlnum, okCharset: okCharset, okMatch: okMatch };
        };

        pwdInput.addEventListener("input", function () {
            pwdInput.setCustomValidity("");
            if (confirmInput) confirmInput.setCustomValidity("");
            evaluate(false);
        });
        if (confirmInput) {
            confirmInput.addEventListener("input", function () {
                confirmInput.setCustomValidity("");
                evaluate(false);
            });
        }

        const form = checklist.closest("form");
        if (form) {
            form.addEventListener("submit", function (e) {
                const res = evaluate(true);
                if (!res.okLength || !res.okAlnum || !res.okCharset) {
                    pwdInput.setCustomValidity("Mật khẩu phải từ 8 đến 20 ký tự, gồm cả chữ cái và chữ số (không chứa khoảng trắng).");
                    pwdInput.reportValidity();
                    e.preventDefault();
                    return;
                }
                if (confirmInput && !res.okMatch) {
                    confirmInput.setCustomValidity("Mật khẩu xác nhận không khớp.");
                    confirmInput.reportValidity();
                    e.preventDefault();
                }
            });
        }

        evaluate(false);
    });
}
