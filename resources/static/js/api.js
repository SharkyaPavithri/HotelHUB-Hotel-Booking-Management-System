(function () {
  const TOKEN = "hotelhub.token";
  function appBase() {
    const path = location.pathname;
    const markers = ["/static/", "/templates/", "/uploads/", "/api/"];
    for (let i = 0; i < markers.length; i++) {
      const at = path.indexOf(markers[i]);
      if (at > 0) return path.slice(0, at);
    }
    if (path === "/HotelHUB" || path.indexOf("/HotelHUB/") === 0) return "/HotelHUB";
    return "";
  }
  const BASE = appBase();
  function url(path) {
    if (!path || path.charAt(0) !== "/") return path;
    return BASE + path;
  }
  function mediaUrl(path) {
    if (!path) return "";
    if (/^(https?:|data:)/i.test(path)) return path;
    if (path.charAt(0) !== "/") return url("/" + path.replace(/^\.\//, ""));
    return url(path);
  }
  const PUBLIC = new Set([
    "home.html", "about.html", "contact.html", "terms.html", "privacy.html", "cookies.html",
    "rooms.html", "room-details.html",
    "events.html", "services.html", "login.html", "register.html",
    "forgot-password.html", "reset-password.html", "logout.html",
    "not-found.html", "error.html"
  ]);

  function page() {
    return (location.pathname.split("/").pop() || "home.html").split("?")[0];
  }

  function qs(name) {
    return new URLSearchParams(location.search).get(name);
  }

  function esc(value) {
    return String(value == null ? "" : value).replace(/[&<>"']/g, function (ch) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[ch];
    });
  }

  function money(value) {
    const amount = Number(value || 0);
    const digits = Math.round(amount * 100) % 100 === 0 ? 0 : 2;
    return "LKR " + amount.toLocaleString("en-LK", { minimumFractionDigits: digits, maximumFractionDigits: digits });
  }

  function when(value) {
    if (!value) return "";
    const date = new Date(String(value).replace(" ", "T"));
    if (Number.isNaN(date.getTime())) return String(value);
    return date.toLocaleString("en-LK", { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
  }

  function day(value) {
    if (!value) return "";
    const date = new Date(String(value).slice(0, 10) + "T00:00:00");
    if (Number.isNaN(date.getTime())) return String(value);
    return date.toLocaleDateString("en-LK", { day: "numeric", month: "short", year: "numeric" });
  }

  function badge(status) {
    const slug = String(status || "pending").toLowerCase().replace(/\s+/g, "-");
    return '<span class="badge badge-' + slug + '">' + esc(status) + "</span>";
  }

  function roleSlug(role) {
    return {
      Customer: "customer",
      Reception: "reception",
      "Event Coordinator": "event-coordinator",
      Finance: "finance",
      Manager: "manager",
      Administrator: "administrator"
    }[role] || "";
  }

  function homeFor(role) {
    if (role === "Reception") return url("/templates/epic8/staff-alerts.html");
    if (role === "Event Coordinator") return url("/templates/epic4/event-review.html");
    if (role === "Finance") return url("/templates/epic6/balances.html");
    if (role === "Manager" || role === "Administrator") return url("/templates/epic7/dashboard.html");
    return url("/templates/epic1/dashboard.html");
  }

  function allowed(file, role, path) {
    if (PUBLIC.has(file)) return true;
    if (!role) return false;
    if (role === "Administrator") return true;
    const staff = ["Reception", "Event Coordinator", "Finance", "Manager", "Administrator"];
    const reports = ["Manager", "Administrator", "Finance"];
    const rules = {
      "users.html": ["Administrator"],
      "room-form.html": ["Administrator"],
      "policies.html": ["Manager", "Administrator"],
      "customers.html": ["Administrator", "Manager", "Reception"],
      "payment.html": ["Finance", "Manager", "Administrator"],
      "balances.html": reports,
      "invoice.html": reports.concat(["Customer"]),
      "revenue-report.html": reports,
      "occupancy-report.html": reports,
      "event-report.html": reports,
      "check-in.html": ["Reception", "Manager", "Administrator"],
      "staff-booking.html": ["Reception", "Manager", "Administrator"],
      "room-status.html": ["Reception", "Manager", "Administrator"],
      "event-review.html": ["Event Coordinator", "Manager", "Administrator"],
      "event-status.html": ["Event Coordinator", "Manager", "Administrator"],
      "staff-requests.html": ["Reception", "Event Coordinator", "Manager", "Administrator"],
      "staff-alerts.html": staff
    };
    if (file === "dashboard.html" && path.indexOf("/epic7/") !== -1) return reports.indexOf(role) !== -1;
    if (rules[file]) return rules[file].indexOf(role) !== -1;
    return role === "Customer" || staff.indexOf(role) !== -1;
  }

  function safeNext(value) {
    if (!value || value.charAt(0) !== "/") return "";
    const relative = BASE && value.indexOf(BASE + "/") === 0 ? value.slice(BASE.length) : value;
    if (relative.indexOf("/templates/") !== 0 && relative.indexOf("/static/") !== 0) return "";
    return value;
  }

  async function api(path, options) {
    const opts = options || {};
    const headers = Object.assign({}, opts.headers || {});
    const token = sessionStorage.getItem(TOKEN);
    if (token) headers.Authorization = "Bearer " + token;
    if (opts.body && !(opts.body instanceof FormData) && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }
    if ((opts.method === "POST" || opts.method === "PUT" || opts.method === "DELETE") && !headers["Idempotency-Key"] && opts.idempotencyKey) {
      headers["Idempotency-Key"] = opts.idempotencyKey;
    }
    const silent = path.indexOf("/api/auth/me") !== -1 || opts.silent;
    if (!silent) {
      document.body.classList.add("is-busy");
      if (!document.querySelector(".busy-bar")) {
        document.body.insertAdjacentHTML("afterbegin", '<div class="busy-bar" role="progressbar" aria-hidden="true"></div>');
      }
    }
    let response;
    try {
      response = await fetch(url(path), {
        method: opts.method || "GET",
        credentials: "same-origin",
        headers: headers,
        body: opts.body && !(opts.body instanceof FormData) && typeof opts.body !== "string"
          ? JSON.stringify(opts.body)
          : opts.body
      });
    } finally {
      document.body.classList.remove("is-busy");
      const bar = document.querySelector(".busy-bar");
      if (bar) bar.remove();
    }
    if (response.status === 204) return null;
    const payload = await response.json().catch(function () { return {}; });
    const anonymous = path.indexOf("/api/auth/login") !== -1 || path.indexOf("/api/auth/register") !== -1
      || path.indexOf("/api/auth/me") !== -1 || path.indexOf("/api/auth/logout") !== -1;
    if (response.status === 401 && !anonymous) {
      sessionStorage.removeItem(TOKEN);
      location.href = url("/templates/epic1/login.html") + "?next=" + encodeURIComponent(location.pathname + location.search);
      throw Object.assign(new Error("Sign in to continue."), { payload: payload });
    }
    if (!response.ok || payload.success === false) {
      throw Object.assign(new Error(payload.message || "The request failed."), { payload: payload, status: response.status });
    }
    return payload.data;
  }

  function fields(form) {
    const data = {};
    new FormData(form).forEach(function (value, key) {
      if (Object.prototype.hasOwnProperty.call(data, key)) {
        if (!Array.isArray(data[key])) data[key] = [data[key]];
        data[key].push(value);
      } else {
        data[key] = value;
      }
    });
    return data;
  }

  function showErrors(form, error) {
    const payload = (error && error.payload) || {};
    const message = payload.message || (error && error.message) || "The request failed.";
    const alert = form.querySelector(".alert-error");
    if (alert) {
      alert.hidden = false;
      const paragraph = alert.querySelector("p");
      if (paragraph) paragraph.textContent = message;
    }
    const errors = payload.errors || {};
    Object.keys(errors).forEach(function (name) {
      const input = form.elements[name] || (name === "username" ? form.elements.identity : null);
      if (!input || !input.setAttribute) return;
      input.classList.add("is-invalid");
      input.setAttribute("aria-invalid", "true");
      let hint = input.parentElement.querySelector(".field-error");
      if (!hint) {
        hint = document.createElement("p");
        hint.className = "field-error";
        input.insertAdjacentElement("afterend", hint);
      }
      hint.textContent = errors[name];
    });
    if (!alert) {
      let live = form.querySelector(".api-error");
      if (!live) {
        live = document.createElement("p");
        live.className = "field-error api-error";
        form.prepend(live);
      }
      live.textContent = message;
    }
  }

  function roomCard(room, href) {
    const sea = (room.facilities || []).some(function (name) { return /sea view/i.test(name); });
    const maintenance = room.status === "Maintenance" || room.status === "Unavailable";
    const guests = Number(room.capacity) === 1 ? "1 guest" : room.capacity + " guests";
    return '<a class="room-card" href="' + esc(href) + '"' +
      ' data-price="' + esc(room.pricePerNight) + '"' +
      ' data-type="' + esc(room.roomType) + '"' +
      ' data-capacity="' + esc(room.capacity) + '"' +
      ' data-status="' + (maintenance ? "maintenance" : "available") + '"' +
      ' data-view="' + (sea ? "sea" : "") + '">' +
      '<div class="card-media" style="--card-image:url(\'' + esc(mediaUrl(room.imageUrl || "")) + '\')"></div>' +
      '<div class="card-body"><div class="cluster">' + badge(room.status) +
      '<span class="pill">' + esc(guests) + "</span></div>" +
      "<h3>" + esc(room.roomNumber) + " · " + esc(room.roomType) + "</h3>" +
      "<p>" + esc(room.description || "") + (sea ? " Sea view." : "") + "</p>" +
      '<div class="room-meta"><span class="price">' + money(room.pricePerNight) + " <small>/ night</small></span></div></div></a>";
  }

  async function loadRooms(form) {
    const grid = document.querySelector(".room-grid");
    if (!grid) return;
    const params = new URLSearchParams();
    const checkIn = form && form.elements.checkIn ? form.elements.checkIn.value : qs("checkIn");
    const checkOut = form && form.elements.checkOut ? form.elements.checkOut.value : qs("checkOut");
    const guests = form && form.elements.guestCount ? form.elements.guestCount.value : qs("guestCount");
    const maxPrice = form && form.elements.maxPrice ? form.elements.maxPrice.value : qs("maxPrice");
    if (checkIn && checkOut) {
      params.set("checkIn", checkIn);
      params.set("checkOut", checkOut);
    }
    if (guests) params.set("guests", guests);
    if (maxPrice) params.set("maxPrice", maxPrice);
    let rooms = await api("/api/rooms" + (params.toString() ? "?" + params.toString() : ""));
    const home = page() === "home.html";
    if (home) rooms = rooms.filter(function (room) { return room.status === "Available"; }).slice(0, 3);
    const prefix = home ? url("/templates/epic2/room-details.html") + "?roomId=" : "room-details.html?roomId=";
    grid.innerHTML = rooms.map(function (room) {
      const query = prefix + room.roomId +
        (checkIn ? "&checkIn=" + encodeURIComponent(checkIn) : "") +
        (checkOut ? "&checkOut=" + encodeURIComponent(checkOut) : "") +
        (guests ? "&guestCount=" + encodeURIComponent(guests) : "");
      return roomCard(room, query);
    }).join("") || '<p class="empty-state">No rooms are free for those dates.</p>';
  }

  async function loadRoomDetails() {
    const id = qs("roomId");
    if (!id) {
      location.href = url("/templates/epic2/rooms.html");
      return;
    }
    const stay = new URLSearchParams();
    if (qs("checkIn")) stay.set("checkIn", qs("checkIn"));
    if (qs("checkOut")) stay.set("checkOut", qs("checkOut"));
    const room = await api("/api/rooms/" + id + (stay.toString() ? "?" + stay.toString() : ""));
    const title = document.querySelector("h1");
    if (title) title.textContent = "Room " + room.roomNumber + " · " + room.roomType;
    const copy = document.querySelector(".room-copy p, .detail-copy p");
    const paragraphs = document.querySelectorAll("main p");
    paragraphs.forEach(function (node) {
      if (node.classList.contains("eyebrow") || node.closest("form") || node.closest("footer")) return;
    });
    const lead = document.querySelector(".room-detail p, main .stack > p");
    if (lead && room.description) lead.textContent = room.description;
    const price = document.querySelector(".price-panel .price");
    if (price) price.textContent = money(room.pricePerNight);
    const amenities = document.querySelector(".amenity-list");
    if (amenities) {
      amenities.innerHTML = (room.facilities || []).map(function (name) {
        return '<li class="pill">' + esc(name) + "</li>";
      }).join("");
    }
    const gallery = document.querySelector(".gallery");
    if (gallery) {
      const shots = (room.images && room.images.length) ? room.images : (room.imageUrl ? [room.imageUrl] : []);
      gallery.innerHTML = shots.map(function (src) {
        return '<div class="shot" style="--shot:url(\'' + esc(mediaUrl(src)) + '\')"></div>';
      }).join("");
    }
    const form = document.querySelector("form");
    if (!form) return;
    form.dataset.nightly = room.pricePerNight;
    form.dataset.capacity = room.capacity;
    if (form.elements.roomId) form.elements.roomId.value = room.roomId;
    if (form.elements.guestCount) {
      form.elements.guestCount.max = room.capacity;
      if (Number(form.elements.guestCount.value) > Number(room.capacity)) form.elements.guestCount.value = room.capacity;
    }
    ["checkIn", "checkOut", "guestCount"].forEach(function (name) {
      if (qs(name) && form.elements[name]) form.elements[name].value = qs(name);
    });
    const hint = form.querySelector(".hint");
    if (hint) hint.textContent = "This room sleeps " + room.capacity + ".";
    const blocked = document.querySelector(".alert-error");
    if (blocked && room.available === false) blocked.hidden = false;
  }

  async function prepareBooking(me) {
    const form = document.querySelector("form");
    if (!form) return;
    const bookingId = qs("bookingId");
    if (bookingId) {
      const booking = await api("/api/bookings/" + bookingId);
      form.elements.roomId.value = booking.roomId;
      form.elements.checkIn.value = String(booking.checkIn).slice(0, 10);
      form.elements.checkOut.value = String(booking.checkOut).slice(0, 10);
      form.elements.guestCount.value = booking.guestCount;
      if (form.elements.specialRequests) form.elements.specialRequests.value = booking.specialRequests || "";
      form.dataset.bookingId = booking.bookingId;
      const title = document.querySelector("h1");
      if (title) title.textContent = "Update room " + booking.roomNumber + ".";
    }
    ["roomId", "checkIn", "checkOut", "guestCount"].forEach(function (name) {
      if (!bookingId && qs(name) && form.elements[name]) form.elements[name].value = qs(name);
    });
    const roomId = form.elements.roomId.value;
    if (!roomId) return;
    const room = await api("/api/rooms/" + roomId);
    form.dataset.nightly = room.pricePerNight;
    form.dataset.capacity = room.capacity;
    form.elements.guestCount.max = room.capacity;
    const title = document.querySelector("h1");
    if (title && !bookingId) title.textContent = "Room " + room.roomNumber + ".";
    const line = document.querySelector(".summary-list li span");
    if (line) line.textContent = "Room " + room.roomNumber;
    const rate = document.querySelector(".summary-list li span + span");
    if (rate) rate.textContent = money(room.pricePerNight) + " / night";
    const hint = form.querySelector(".hint");
    if (hint) hint.textContent = "Capacity is " + room.capacity + ".";
    if (me && me.role !== "Customer") return;
  }

  function todayStamp() {
    const date = new Date();
    return date.getFullYear() + "-" + String(date.getMonth() + 1).padStart(2, "0") + "-" + String(date.getDate()).padStart(2, "0");
  }

  function bookingBucket(booking) {
    const out = String(booking.checkOut || "").slice(0, 10);
    const done = ["Checked-out", "Cancelled", "No-show"].indexOf(booking.status) !== -1;
    return done || (out && out < todayStamp()) ? "past" : "upcoming";
  }

  function bookingItem(booking) {
    const ref = "HB-" + booking.bookingId;
    const paid = Number(booking.outstanding) <= 0 ? "paid" : money(booking.outstanding) + " outstanding";
    const closed = bookingBucket(booking) === "past";
    const actions = closed
      ? '<a class="btn" href="../epic6/payment-status.html">Invoices</a>'
      : '<a class="btn" href="booking.html?bookingId=' + booking.bookingId + '">Change dates</a>' +
        '<a class="btn btn-ghost" href="booking-cancel.html?bookingId=' + booking.bookingId + '">Request cancellation</a>';
    return "<li data-bucket=\"" + bookingBucket(booking) + "\"><article><div class=\"spread\"><h2>Room " + esc(booking.roomNumber) + " · " + esc(booking.roomType) +
      "</h2>" + badge(booking.status) + "</div><p>" + esc(day(booking.checkIn)) + " – " + esc(day(booking.checkOut)) +
      " · " + esc(booking.guestCount) + (Number(booking.guestCount) === 1 ? " guest · " : " guests · ") + esc(ref) + "</p><p class=\"price\">" + money(booking.totalAmount) +
      " <small>" + esc(paid) + "</small></p><div class=\"cluster\">" + actions + "</div></article></li>";
  }

  function filterBookings(filter) {
    const list = document.querySelector(".booking-list");
    if (!list) return;
    const items = list.querySelectorAll("li[data-bucket]");
    let shown = 0;
    items.forEach(function (item) {
      const match = filter === "all" || item.dataset.bucket === filter;
      item.hidden = !match;
      if (match) shown += 1;
    });
    let empty = list.querySelector(".js-empty-filter");
    if (!shown) {
      if (!empty) {
        empty = document.createElement("li");
        empty.className = "js-empty-filter";
        list.appendChild(empty);
      }
      empty.innerHTML = '<p class="empty-state">No ' + (filter === "all" ? "" : filter + " ") + "bookings.</p>";
      empty.hidden = false;
    } else if (empty) {
      empty.hidden = true;
    }
  }

  function liveRefresh(load) {
    if (window.__hotelhubLive) clearInterval(window.__hotelhubLive);
    window.__hotelhubLive = setInterval(function () {
      load().catch(function () { /* keep the last good board */ });
    }, 8000);
  }

  function stampLive() {
    const stamp = document.getElementById("live-stamp");
    if (stamp) stamp.textContent = "Updated " + new Date().toLocaleTimeString("en-LK", { hour: "2-digit", minute: "2-digit", second: "2-digit" });
  }

  async function fillAdminDesk() {
    const report = await api("/api/admin/reports?type=dashboard");
    const stats = document.querySelectorAll(".stat b");
    if (stats[0]) stats[0].textContent = String(report.arrivalsToday);
    if (stats[1]) stats[1].textContent = String(report.inHouse);
    if (stats[2]) stats[2].textContent = (report.occupancyPercent || 0) + "%";
    if (stats[3]) stats[3].textContent = money(report.collectedToday).replace("LKR ", "");
    if (stats[4]) stats[4].textContent = String(report.pendingBookings);
    if (stats[5]) stats[5].textContent = String(report.newMessages);
    if (stats[6]) stats[6].textContent = String(report.openRequests);
    if (stats[7]) stats[7].textContent = String(report.guestCount);
    const list = document.getElementById("live-activity");
    if (list) {
      const rows = report.activity || [];
      list.innerHTML = rows.map(function (row) {
        return "<li><strong>" + esc(row.action) + " · " + esc(row.entity) + "</strong><p>" +
          esc(row.actor) + (row.details ? " — " + esc(row.details) : "") + " · " + esc(when(row.createdAt)) + "</p></li>";
      }).join("") || "<li><p>No house activity yet.</p></li>";
    }
    stampLive();
  }

  async function fillDeskQueue() {
    const queue = await api("/api/desk/queue");
    const messages = document.getElementById("desk-messages");
    if (messages) {
      messages.innerHTML = (queue.messages || []).map(function (item) {
        return "<li data-read=\"" + (item.status === "New" ? "false" : "true") + "\" data-contact-id=\"" + esc(item.messageId) +
          "\"><strong>" + esc(item.topic) + "</strong><p>" + esc(item.fullName) + " · " + esc(item.email) + " — " +
          esc(item.message) + "</p></li>";
      }).join("") || "<li><p>No contact messages.</p></li>";
    }
    const requests = document.getElementById("desk-requests");
    if (requests) {
      requests.innerHTML = (queue.requests || []).map(function (item) {
        return "<li><strong>" + esc(item.serviceName) + " · " + esc(item.status) + "</strong><p>" +
          esc(item.guestName) + (item.bookingId ? " · HB-" + item.bookingId : "") +
          (item.notes ? " — " + esc(item.notes) : "") + '</p><p><a href="../epic5/staff-requests.html">Update request</a></p></li>';
      }).join("") || "<li><p>No open service needs.</p></li>";
    }
    const bookings = document.getElementById("desk-bookings");
    if (bookings) {
      bookings.innerHTML = (queue.bookings || []).map(function (item) {
        return "<li><article><div class=\"spread\"><h3>" + esc(item.guestName) + " · " + esc(item.roomNumber) + "</h3>" +
          badge(item.status) + "</div><p>" + esc(day(item.checkIn)) + " – " + esc(day(item.checkOut)) +
          '</p><a href="../epic3/check-in.html">Open arrivals</a></article></li>';
      }).join("") || "<li><p>No stays waiting on the desk.</p></li>";
    }
    const needs = document.getElementById("desk-needs");
    if (needs) {
      needs.innerHTML = (queue.needs || []).map(function (item) {
        return "<li><strong>" + esc(item.guestName) + " · Room " + esc(item.roomNumber) + "</strong><p>" +
          esc(item.specialRequests) + "</p></li>";
      }).join("") || "<li><p>No special requests on open stays.</p></li>";
    }
    stampLive();
  }

  function paintDeskBar(me) {
    if (!me || (me.role !== "Administrator" && me.role !== "Reception" && me.role !== "Manager")) return;
    if (document.querySelector(".desk-bar")) return;
    const header = document.querySelector(".site-header");
    if (!header) return;
    const links = me.role === "Reception"
      ? [
          ["/templates/epic8/staff-alerts.html", "Guest issues"],
          ["/templates/epic3/check-in.html", "Arrivals"],
          ["/templates/epic5/staff-requests.html", "Needs"],
          ["/templates/epic3/staff-booking.html", "Book for guest"],
          ["/templates/epic7/customers.html", "Guests"],
          ["/templates/epic2/room-status.html", "Rooms"]
        ]
      : me.role === "Administrator"
      ? [
          ["/templates/epic7/dashboard.html", "Live house"],
          ["/templates/epic8/staff-alerts.html", "Guest issues"],
          ["/templates/epic3/check-in.html", "Arrivals"],
          ["/templates/epic5/staff-requests.html", "Needs"],
          ["/templates/epic7/customers.html", "Guests"],
          ["/templates/epic7/users.html", "Staff"],
          ["/templates/epic6/balances.html", "Money"],
          ["/templates/epic4/event-review.html", "Events"],
          ["/templates/epic2/room-form.html", "Rooms"]
        ]
      : [
          ["/templates/epic7/dashboard.html", "Live house"],
          ["/templates/epic8/staff-alerts.html", "Guest issues"],
          ["/templates/epic3/check-in.html", "Arrivals"],
          ["/templates/epic7/customers.html", "Guests"],
          ["/templates/epic6/balances.html", "Money"],
          ["/templates/epic8/occupancy-report.html", "Reports"]
        ];
    const bar = document.createElement("div");
    bar.className = "desk-bar";
    bar.innerHTML = '<div class="container">' + links.map(function (item) {
      const href = url(item[0]);
      const current = location.pathname.indexOf(item[0]) !== -1 ? ' aria-current="page"' : "";
      return '<a href="' + href + '"' + current + ">" + item[1] + "</a>";
    }).join("") + "</div>";
    header.insertAdjacentElement("afterend", bar);
  }

  async function renderPage(me) {
    const file = page();
    const path = location.pathname;
    if (file === "home.html" || file === "rooms.html") await loadRooms(document.querySelector(".filter-bar"));
    if (file === "room-details.html") await loadRoomDetails();
    if (file === "booking.html") await prepareBooking(me);
    if (file === "booking-confirmation.html" && qs("bookingId")) {
      const booking = await api("/api/bookings/" + qs("bookingId"));
      const title = document.querySelector("h1");
      const copy = document.querySelector(".confirm-panel p:not(.eyebrow)");
      if (title) title.textContent = "Booking " + booking.status.toLowerCase() + ".";
      if (copy) {
        copy.textContent = "Room " + booking.roomNumber + " is held for " + day(booking.checkIn) + " to " +
          day(booking.checkOut) + ". Reference HB-" + booking.bookingId + ". Total " + money(booking.totalAmount) + ".";
      }
      const pay = document.querySelector('a[href*="payment.html"]');
      if (pay && me && me.role === "Customer") {
        pay.href = "../epic6/payment-status.html";
        pay.textContent = "Payment status";
      } else if (pay) {
        pay.href = "../epic6/payment.html?bookingId=" + booking.bookingId;
      }
    }
    if (file === "reset-password.html" && !qs("ticket") && !qs("token")) {
      location.href = url("/templates/epic1/forgot-password.html");
      return;
    }
    if (file === "my-bookings.html") {
      const list = document.querySelector(".booking-list");
      document.querySelectorAll(".tabs .tab").forEach(function (tab) {
        tab.addEventListener("click", function () {
          document.querySelectorAll(".tabs .tab").forEach(function (other) {
            other.classList.toggle("is-active", other === tab);
            other.setAttribute("aria-selected", other === tab ? "true" : "false");
          });
          filterBookings(tab.dataset.filter || "all");
        });
      });
      if (me && me.role !== "Customer") {
        try {
          const rows = await api("/api/bookings");
          const items = Array.isArray(rows) ? rows : [];
          const heading = document.querySelector("h1");
          if (heading) heading.textContent = "All stays in the house.";
          if (list) {
            list.innerHTML = items.length ? items.map(function (booking) {
              return "<li data-bucket=\"" + bookingBucket(booking) + "\"><article><div class=\"spread\"><h2>" +
                esc(booking.customerName) + " · Room " + esc(booking.roomNumber) + "</h2>" + badge(booking.status) +
                "</div><p>" + esc(day(booking.checkIn)) + " – " + esc(day(booking.checkOut)) + " · HB-" +
                esc(booking.bookingId) + "</p><div class=\"cluster\"><a class=\"btn\" href=\"check-in.html\">Arrivals</a></div></article></li>";
            }).join("") : "<li><p class=\"empty-state\">No bookings yet.</p></li>";
          }
          filterBookings("all");
        } catch (error) {
          if (list) list.innerHTML = "<li><p class=\"empty-state\">" + esc(error.message) + "</p></li>";
        }
      } else {
        try {
          const rows = await api("/api/bookings/my");
          const items = Array.isArray(rows) ? rows : [];
          if (list) {
            list.innerHTML = items.length ? items.map(bookingItem).join("") : "<li><p class=\"empty-state\">You have no bookings yet.</p></li>";
          }
          filterBookings("all");
        } catch (error) {
          if (list) list.innerHTML = "<li><p class=\"empty-state\">" + esc(error.message) + "</p></li>";
        }
      }
    }
    if (file === "booking-cancel.html") {
      const id = qs("bookingId");
      const heading = document.querySelector("h1");
      if (heading && id) heading.textContent = "Cancel HB-" + id + ".";
    }
    if (file === "dashboard.html" && path.indexOf("/epic1/") !== -1 && me && me.role !== "Customer") {
      location.href = homeFor(me.role);
      return;
    }
    if (file === "dashboard.html" && path.indexOf("/epic1/") !== -1 && me) {
      const heading = document.querySelector("h1");
      if (heading) heading.textContent = "Hello, " + me.fullName.split(" ")[0] + ".";
      const bookings = await api("/api/bookings/my");
      const notes = await api("/api/notifications");
      const open = bookings.filter(function (row) { return row.status !== "Cancelled" && row.status !== "Checked-out"; });
      const stats = document.querySelectorAll(".stat b");
      if (stats[0]) stats[0].textContent = open[0] ? day(open[0].checkIn) : "None";
      if (stats[1]) stats[1].textContent = String(open.length);
      const balance = open.reduce(function (sum, row) { return sum + Number(row.outstanding || 0); }, 0);
      if (stats[2]) stats[2].textContent = money(balance).replace("LKR ", "");
      if (stats[3]) stats[3].textContent = String(notes.filter(function (note) { return !note.read; }).length);
      const current = document.querySelector(".dash-split .card");
      if (current && open[0]) {
        current.innerHTML = '<div class="spread"><h3>Room ' + esc(open[0].roomNumber) + " · " + esc(open[0].roomType) +
          "</h3>" + badge(open[0].status) + "</div><p>" + esc(day(open[0].checkIn)) + " to " + esc(day(open[0].checkOut)) +
          " · " + esc(open[0].guestCount) + (Number(open[0].guestCount) === 1 ? " guest · " : " guests · ") + money(open[0].totalAmount) + "</p>" +
          '<a href="../epic3/my-bookings.html">Open booking</a>';
      } else if (current) {
        current.innerHTML = '<p>No stay booked yet.</p><a href="../epic2/rooms.html">Browse rooms</a>';
      }
      const notices = document.querySelector(".notice-list");
      if (notices) {
        notices.innerHTML = notes.slice(0, 5).map(function (note) {
          return '<li data-read="' + (note.read ? "true" : "false") + '"><strong>' + esc(note.title) + "</strong><p>" + esc(note.message) + "</p></li>";
        }).join("") || "<li><p>No notices yet.</p></li>";
      }
    }
    if (file === "dashboard.html" && path.indexOf("/epic7/") !== -1) {
      await fillAdminDesk();
      liveRefresh(fillAdminDesk);
    }
    if (file === "profile.html" && me) {
      const form = document.querySelector("form");
      if (form) {
        if (form.elements.fullName) form.elements.fullName.value = me.fullName || "";
        if (form.elements.email) {
          form.elements.email.value = me.email || "";
          form.elements.email.readOnly = true;
        }
        if (form.elements.username) {
          form.elements.username.value = me.username || "";
          form.elements.username.readOnly = true;
        }
        if (form.elements.phone) form.elements.phone.value = me.phone || "";
        if (form.elements.address) form.elements.address.value = me.address || "";
      }
      const download = document.getElementById("download-my-data");
      if (download) {
        download.addEventListener("click", function () {
          api("/api/auth/export").then(function (payload) {
            const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
            const link = document.createElement("a");
            link.href = URL.createObjectURL(blob);
            link.download = "hotelhub-my-data.json";
            link.click();
            URL.revokeObjectURL(link.href);
          }).catch(function (error) {
            window.alert(error.message);
          });
        });
      }
      const everywhere = document.getElementById("sign-out-everywhere");
      if (everywhere) {
        everywhere.addEventListener("click", function () {
          api("/api/auth/logout-all", { method: "POST" }).then(function () {
            sessionStorage.removeItem(TOKEN);
            location.href = url("/templates/epic1/login.html");
          }).catch(function (error) { window.alert(error.message); });
        });
      }
      const closeAccount = document.getElementById("close-my-account");
      if (closeAccount) {
        closeAccount.addEventListener("click", function () {
          if (!window.confirm(closeAccount.dataset.confirm || "Close this account?")) return;
          api("/api/auth/account", { method: "DELETE" }).then(function () {
            sessionStorage.removeItem(TOKEN);
            location.href = url("/static/html/home.html");
          }).catch(function (error) { window.alert(error.message); });
        });
      }
    }
    if (file === "events.html") {
      const venues = await api("/api/events/venues");
      const packages = await api("/api/events/packages");
      const grid = document.querySelector(".venue-grid");
      if (grid && venues.length) {
        const first = venues[0];
        const rest = venues.slice(1).map(function (venue) {
          return '<article class="venue-card"><div class="banner is-compact" style="--venue-image:url(\'' + esc(mediaUrl(venue.imageUrl)) +
            '\')"></div><div class="card-body"><div class="cluster"><span class="pill">' + esc(venue.capacity) +
            ' guests</span></div><h2>' + esc(venue.venueName) + "</h2><p>" + esc(venue.description || venue.location || "") +
            " From " + money(venue.basePrice) + ".</p>" +
            '<a class="btn" href="event-request.html?eventVenueId=' + venue.eventVenueId + '">Request this venue</a></div></article>';
        }).join("");
        grid.innerHTML = '<article class="venue-card"><div class="banner" style="--venue-image:url(\'' + esc(mediaUrl(first.imageUrl)) +
          '\')"></div><div class="card-body"><div class="cluster">' + badge(first.status || "Available") + '<span class="pill">' +
          esc(first.capacity) + " guests</span></div><h2>" + esc(first.venueName) + "</h2><p>" +
          esc(first.description || "") + " From " + money(first.basePrice) + ".</p>" +
          '<a class="btn btn-primary" href="event-request.html?eventVenueId=' + first.eventVenueId + '">Request this venue</a></div></article>' +
          '<div class="stack">' + rest + "</div>";
      }
      const packs = document.querySelector(".package-grid");
      if (packs) {
        packs.innerHTML = packages.map(function (item) {
          return '<article class="package-card"><h3>' + esc(item.packageName) + "</h3><p>" + esc(item.description || "") +
            '</p><p class="price">' + money(item.price) + "</p></article>";
        }).join("");
      }
    }
    if (file === "event-request.html") {
      const form = document.querySelector("form");
      const venues = await api("/api/events/venues");
      const packages = await api("/api/events/packages");
      if (form && form.elements.eventVenueId) {
        form.elements.eventVenueId.innerHTML = venues.map(function (venue) {
          return '<option value="' + venue.eventVenueId + '" data-capacity="' + venue.capacity + '">' + esc(venue.venueName) + "</option>";
        }).join("");
        if (qs("eventVenueId")) form.elements.eventVenueId.value = qs("eventVenueId");
      }
      if (form && form.elements.eventPackageId) {
        form.elements.eventPackageId.innerHTML = '<option value="">No package yet</option>' + packages.map(function (item) {
          return '<option value="' + item.eventPackageId + '" data-venue="' + item.eventVenueId + '">' + esc(item.packageName) + "</option>";
        }).join("");
      }
    }
    if (file === "event-review.html" || file === "staff-alerts.html") {
      const body = document.querySelector("tbody");
      if (body && file === "event-review.html") {
        const events = await api("/api/events");
        body.innerHTML = events.map(function (event) {
          return "<tr><td>" + esc(event.customerName) + "</td><td>" + esc(event.eventType) + "</td><td>" + esc(event.venueName) +
            "</td><td>" + esc(when(event.eventStart)) + "</td><td>" + esc(event.guestCount) + "</td><td>" + badge(event.status) +
            '</td><td><a class="btn" href="event-status.html?eventBookingId=' + event.eventBookingId + '">Review</a></td></tr>';
        }).join("") || "<tr><td colspan=\"7\">No event requests yet.</td></tr>";
      }
      if (file === "staff-alerts.html") {
        await fillDeskQueue();
        liveRefresh(fillDeskQueue);
      }
    }
    if (file === "event-status.html" && qs("eventBookingId")) {
      const event = await api("/api/events/" + qs("eventBookingId"));
      const form = document.querySelector("form");
      if (form) {
        if (form.elements.status) form.elements.status.value = event.status;
        if (form.elements.estimatedAmount) form.elements.estimatedAmount.value = event.estimatedAmount;
        if (form.elements.notes) form.elements.notes.value = event.notes || "";
        form.dataset.eventId = event.eventBookingId;
      }
      const heading = document.querySelector("h1");
      if (heading) heading.textContent = event.venueName + " · " + event.eventType;
    }
    if (file === "services.html") {
      const services = await api("/api/services");
      const grid = document.querySelector(".service-grid");
      if (grid) {
        grid.innerHTML = services.map(function (service) {
          return '<article class="service-card"><header><h2>' + esc(service.serviceName) + '</h2><span class="price">' +
            money(service.price) + "</span></header><p>" + esc(service.description || "") + "</p></article>";
        }).join("");
      }
    }
    if (file === "service-request.html") {
      const form = document.querySelector("form");
      const bookings = await api("/api/bookings/my");
      const services = await api("/api/services");
      if (form && form.elements.bookingId) {
        form.elements.bookingId.innerHTML = bookings.map(function (booking) {
          return '<option value="' + booking.bookingId + '">HB-' + booking.bookingId + " · Room " + esc(booking.roomNumber) + "</option>";
        }).join("") || "<option value=\"\">Book a room first</option>";
      }
      if (form && form.elements.serviceId) {
        form.elements.serviceId.innerHTML = services.map(function (service) {
          return '<option value="' + service.serviceId + '">' + esc(service.serviceName) + " · " + money(service.price) + "</option>";
        }).join("");
      }
    }
    if (file === "staff-requests.html") {
      const rows = await api("/api/service-requests");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = rows.map(function (row) {
          const ref = row.bookingId ? "HB-" + row.bookingId : "Event " + row.eventBookingId;
          return "<tr><td>" + esc(ref) + "</td><td>" + esc(row.serviceName) + "</td><td>" + esc(row.quantity) +
            "</td><td>" + esc(row.requestNotes || "") + "</td><td><select data-action=\"service-status\" data-id=\"" +
            row.serviceRequestId + "\" aria-label=\"Status\">" +
            ["Pending", "In Progress", "Completed", "Cancelled"].map(function (status) {
              return '<option' + (status === row.status ? " selected" : "") + ">" + status + "</option>";
            }).join("") + "</select></td></tr>";
        }).join("") || "<tr><td colspan=\"5\">No service requests yet.</td></tr>";
      }
    }
    if (file === "check-in.html") {
      const rows = await api("/api/bookings");
      const body = document.querySelector("tbody");
      if (body) {
        const active = rows.filter(function (row) {
          return row.status === "Pending" || row.status === "Confirmed" || row.status === "Checked-in" || row.status === "No-show";
        });
        body.innerHTML = active.map(function (row) {
          let action = "";
          if (row.status === "Pending") {
            action = '<button class="btn btn-primary" type="button" data-action="confirm" data-id="' + row.bookingId +
              '" data-in="' + esc(String(row.checkIn).slice(0, 10)) + '" data-out="' + esc(String(row.checkOut).slice(0, 10)) +
              '" data-guests="' + esc(row.guestCount) + '" data-confirm="Confirm HB-' + row.bookingId + '?">Confirm</button>';
          } else if (row.status === "Confirmed") {
            action = '<button class="btn btn-primary" type="button" data-action="check-in" data-id="' + row.bookingId +
              '" data-confirm="Check ' + esc(row.customerName) + " into room " + esc(row.roomNumber) + '?">Check in</button>';
          } else if (row.status === "Checked-in") {
            action = '<button class="btn" type="button" data-action="check-out" data-id="' + row.bookingId +
              '" data-confirm="Check ' + esc(row.customerName) + " out of room " + esc(row.roomNumber) + '?">Check out</button>';
          }
          return "<tr><td>" + esc(row.customerName) + "</td><td>" + esc(row.roomNumber) + "</td><td>" +
            esc(day(row.checkIn)) + " – " + esc(day(row.checkOut)) + "</td><td>" + badge(row.status) + "</td><td>" + action + "</td></tr>";
        }).join("") || "<tr><td colspan=\"5\">No arrivals waiting.</td></tr>";
      }
    }
    if (file === "staff-booking.html") {
      const rooms = await api("/api/rooms");
      const form = document.querySelector("form");
      if (form && form.elements.roomId) {
        form.elements.roomId.innerHTML = rooms.map(function (room) {
          return '<option value="' + room.roomId + '">' + esc(room.roomNumber) + " · " + esc(room.roomType) + " · " + money(room.pricePerNight) + "</option>";
        }).join("");
      }
    }
    if (file === "room-status.html") {
      const rooms = await api("/api/rooms");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = rooms.map(function (room) {
          return "<tr><td>" + esc(room.roomNumber) + "</td><td>" + esc(room.roomType) + "</td><td><select name=\"status-" +
            room.roomId + '" aria-label="Status for room ' + esc(room.roomNumber) + '">' +
            ["Available", "Occupied", "Maintenance", "Unavailable"].map(function (status) {
              return "<option" + (status === room.status ? " selected" : "") + ">" + status + "</option>";
            }).join("") + "</select></td></tr>";
        }).join("");
      }
    }
    if (file === "room-form.html") {
      const types = await api("/api/room-types");
      const form = document.querySelector("form");
      if (form && form.elements.roomTypeId) {
        const current = form.elements.roomTypeId.selectedOptions[0] ? form.elements.roomTypeId.selectedOptions[0].textContent : "";
        form.elements.roomTypeId.innerHTML = types.map(function (type) {
          return '<option value="' + type.roomTypeId + '"' + (type.typeName === current.trim() ? " selected" : "") + ">" + esc(type.typeName) + "</option>";
        }).join("");
      }
    }
    if (file === "payment.html") {
      const form = document.querySelector("form");
      if (form) {
        if (qs("bookingId")) {
          form.insertAdjacentHTML("afterbegin", '<input type="hidden" name="bookingId" value="' + esc(qs("bookingId")) + '">');
          const label = form.querySelector("small");
          if (label) label.textContent = "HB-" + qs("bookingId");
        }
        if (qs("eventBookingId")) {
          form.insertAdjacentHTML("afterbegin", '<input type="hidden" name="eventBookingId" value="' + esc(qs("eventBookingId")) + '">');
        }
      }
    }
    if (file === "payment-status.html") {
      const body = document.querySelector("tbody");
      if (me && me.role !== "Customer" && ["Finance", "Manager", "Administrator"].indexOf(me.role) === -1) {
        if (body) body.innerHTML = "<tr><td colspan=\"6\">This page lists a guest’s own invoices. Finance opens balances for the house.</td></tr>";
      } else {
        try {
          const rows = await api("/api/invoices");
          const items = Array.isArray(rows) ? rows : [];
          if (body) {
            body.innerHTML = items.map(function (row) {
              const ref = row.bookingId ? "HB-" + row.bookingId : (row.eventBookingId ? "Event " + row.eventBookingId : "—");
              return "<tr><td>" + esc(row.invoiceNumber) + "</td><td>" + esc(day(row.issueDate)) + "</td><td>" + esc(row.description || ref) +
                "</td><td>" + money(row.total) + "</td><td>" + badge(row.status) +
                '</td><td><a class="btn" href="invoice.html?invoiceId=' + row.invoiceId + '">Open</a></td></tr>';
            }).join("") || "<tr><td colspan=\"6\">No invoices have been issued on your account yet.</td></tr>";
          }
        } catch (error) {
          if (body) body.innerHTML = "<tr><td colspan=\"6\">" + esc(error.message) + "</td></tr>";
        }
      }
    }
    if (file === "balances.html") {
      const rows = await api("/api/payments/balances");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = rows.map(function (row) {
          const kind = row.bookingId ? "Room" : "Event";
          const ref = row.bookingId ? "HB-" + row.bookingId : "Event " + row.eventBookingId;
          return "<tr><td>" + kind + "</td><td>" + esc(ref) + "</td><td>" + esc(row.customerName || "") + "</td><td>" +
            money(row.totalAmount) + "</td><td>" + money(Number(row.totalAmount) - Number(row.outstanding)) + "</td><td>" +
            money(row.outstanding) + "</td></tr>";
        }).join("") || "<tr><td colspan=\"6\">Nothing is outstanding.</td></tr>";
      }
    }
    if (file === "invoice.html" && qs("invoiceId")) {
      const invoice = await api("/api/invoices/" + qs("invoiceId"));
      const sheet = document.querySelector(".invoice-sheet");
      if (sheet) {
        const nodes = sheet.querySelectorAll(".invoice-top p");
        if (nodes[2]) nodes[2].textContent = invoice.invoiceNumber;
        if (nodes[3]) nodes[3].textContent = "Issued " + day(invoice.issueDate);
        const status = sheet.querySelector(".badge");
        if (status) status.outerHTML = badge(invoice.status);
        const parties = sheet.querySelectorAll(".invoice-parties p");
        if (parties[0]) parties[0].innerHTML = "<strong class=\"ink\">Bill to</strong><br>" + esc(invoice.customerName || "") + "<br>" + esc(invoice.customerEmail || "");
        if (parties[1]) parties[1].innerHTML = "<strong class=\"ink\">Booking</strong><br>" +
          esc(invoice.bookingId ? "HB-" + invoice.bookingId : (invoice.eventBookingId ? "Event " + invoice.eventBookingId : "")) +
          "<br>" + esc(invoice.description || "") + (invoice.stay ? "<br>" + esc(invoice.stay) : "");
        const total = sheet.querySelector(".invoice-total");
        if (total) total.textContent = "Total " + money(invoice.total);
        const amounts = sheet.querySelectorAll("tbody td + td");
        if (amounts[0]) amounts[0].textContent = money(invoice.subtotal);
        if (amounts[1]) amounts[1].textContent = money(invoice.taxAmount);
        const line = sheet.querySelector("tbody td");
        if (line) line.textContent = invoice.description || "Stay";
      }
      const back = document.querySelector('a[href*="balances.html"]');
      if (back && me && me.role === "Customer") {
        back.href = "payment-status.html";
        back.textContent = "My invoices";
      }
    }
    if (file === "notifications.html") {
      const notes = await api("/api/notifications");
      const list = document.querySelector(".notice-list");
      if (list) {
        list.innerHTML = notes.map(function (note) {
          return '<li data-read="' + (note.read ? "true" : "false") + '" data-action="read-note" data-id="' + note.notificationId +
            '"><strong>' + esc(note.title) + "</strong><p>" + esc(note.message) + "</p></li>";
        }).join("") || "<li><p>No notifications yet.</p></li>";
      }
    }
    if (file === "customers.html") {
      const rows = await api("/api/admin/customers");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = rows.map(function (row) {
          const button = row.accountStatus === "Active" && document.body.dataset.role === "administrator"
            ? '<button class="btn" type="button" data-action="deactivate" data-id="' + row.customerId + '" data-confirm="Deactivate this guest account? Past bookings stay on record.">Deactivate</button>'
            : "";
          return "<tr><td>" + esc(row.fullName) + "</td><td>" + esc(row.email) + "</td><td>" + esc(row.phone || "") +
            "</td><td>" + badge(row.accountStatus) + "</td><td>" + button + "</td></tr>";
        }).join("") || "<tr><td colspan=\"5\">No customer accounts yet.</td></tr>";
      }
      const search = document.getElementById("q");
      if (search && body) {
        search.addEventListener("input", function () {
          const q = search.value.trim().toLowerCase();
          Array.from(body.querySelectorAll("tr")).forEach(function (row) {
            row.hidden = q && row.textContent.toLowerCase().indexOf(q) === -1;
          });
        });
      }
    }
    if (file === "users.html") {
      const rows = await api("/api/admin/users");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = rows.map(function (row) {
          return "<tr><td>" + esc(row.fullName) + "</td><td>" + esc(row.email) + "</td><td>" + esc(row.role) +
            "</td><td>" + badge(row.accountStatus) + "</td></tr>";
        }).join("");
      }
    }
    if (file === "policies.html") {
      const rows = await api("/api/admin/policies");
      const form = document.querySelector("form");
      rows.forEach(function (policy) {
        if (form && form.elements[policy.policyKey]) form.elements[policy.policyKey].value = policy.policyValue;
      });
    }
    if (file === "occupancy-report.html") {
      const report = await api("/api/admin/reports?type=occupancy");
      const list = document.querySelector(".report-list");
      if (list) {
        list.innerHTML = (report.rooms || []).map(function (room) {
          const pct = report.rooms && room.nightsInRange ? Math.round(room.nightsBooked * 100 / room.nightsInRange) : 0;
          return "<li><span>" + esc(room.roomNumber) + '</span><span class="meter" aria-hidden="true"><span style="--meter:' +
            pct + '%"></span></span><span>' + pct + "%</span></li>";
        }).join("");
      }
      const heading = document.querySelector(".report-card h2");
      if (heading) heading.textContent = "Occupancy " + report.occupancyPercent + "%";
    }
    if (file === "revenue-report.html") {
      const report = await api("/api/admin/reports?type=revenue");
      const stats = document.querySelectorAll(".stat b");
      if (stats[0]) stats[0].textContent = money(report.total).replace("LKR ", "");
      const body = document.querySelector("tbody");
      if (body) {
        body.innerHTML = (report.lines || []).map(function (line) {
          return "<tr><td>" + esc(line.month) + "</td><td></td><td>" + esc(line.method) + "</td><td>" +
            badge("Completed") + "</td><td>" + money(line.amount) + "</td></tr>";
        }).join("") || "<tr><td colspan=\"5\">No payments in this period.</td></tr>";
      }
    }
    if (file === "event-report.html") {
      const report = await api("/api/admin/reports?type=events");
      const list = document.querySelector(".report-list") || document.querySelector("tbody");
      if (list) {
        const html = (report.byStatus || []).map(function (row) {
          if (list.tagName === "TBODY") return "<tr><td>" + esc(row.status) + "</td><td>" + esc(row.count) + "</td></tr>";
          return "<li><span>" + esc(row.status) + "</span><span>" + esc(row.count) + "</span></li>";
        }).join("");
        list.innerHTML = html || (list.tagName === "TBODY" ? "<tr><td colspan=\"2\">No events in this period.</td></tr>" : "<li>No events in this period.</li>");
      }
    }
    if (file === "rooms.html" && location.search) {
      const chip = document.querySelector(".chips .chip.is-active");
      if (chip) chip.click();
    }
  }

  async function submitForm(form) {
    const file = page();
    const data = fields(form);
    const button = form.querySelector("[type=submit]");
    if (button) button.disabled = true;
    if (!form.dataset.idem) form.dataset.idem = (crypto.randomUUID && crypto.randomUUID()) || String(Date.now());
    try {
      if (file === "contact.html") {
        await api("/api/contact", {
          method: "POST",
          idempotencyKey: form.dataset.idem,
          body: { name: data.name, email: data.email, topic: data.topic, message: data.message }
        });
        const alert = form.querySelector(".alert-success");
        if (alert) {
          alert.hidden = false;
          const paragraph = alert.querySelector("p");
          if (paragraph) paragraph.textContent = "The front desk has your message. We will reply to " + data.email + ".";
        } else {
          form.insertAdjacentHTML("afterbegin", '<p class="hint">The front desk has your message. We will reply to ' + esc(data.email) + ".</p>");
        }
        form.reset();
        return;
      }
      if (file === "login.html") {
        const session = await api("/api/auth/login", { method: "POST", body: { username: data.identity, password: data.password } });
        sessionStorage.setItem(TOKEN, session.token);
        const next = safeNext(qs("next"));
        const nextFile = next ? next.split("/").pop().split("?")[0] : "";
        location.href = next && allowed(nextFile, session.role, next) ? next : homeFor(session.role);
        return;
      }
      if (file === "register.html") {
        const session = await api("/api/auth/register", {
          method: "POST",
          body: {
            fullName: data.fullName, email: data.email, phone: data.phone, username: data.username,
            password: data.password, confirmPassword: data.confirmPassword, address: data.address || null
          }
        });
        sessionStorage.setItem(TOKEN, session.token);
        location.href = homeFor(session.role);
        return;
      }
      if (file === "forgot-password.html") {
        if (form.dataset.step === "code") {
          const verified = await api("/api/auth/verify-reset-code", {
            method: "POST",
            body: { email: data.email, code: data.code }
          });
          location.href = url("/templates/epic1/reset-password.html") + "?ticket=" + encodeURIComponent(verified.ticket);
          return;
        }
        await api("/api/auth/forgot-password", { method: "POST", body: { email: data.email } });
        const emailForm = document.getElementById("forgot-email-form");
        const codeForm = document.getElementById("forgot-code-form");
        if (emailForm) emailForm.hidden = true;
        if (codeForm) {
          codeForm.hidden = false;
          const hidden = document.getElementById("code-email");
          if (hidden) hidden.value = data.email;
          const hint = document.getElementById("code-hint");
          if (hint) hint.textContent = "If " + data.email + " is on an account, the code is in that inbox.";
          const codeInput = document.getElementById("code");
          if (codeInput) codeInput.focus();
        }
        return;
      }
      if (file === "reset-password.html") {
        const session = await api("/api/auth/reset-password", {
          method: "POST",
          body: { token: qs("ticket") || qs("token"), password: data.password, confirmPassword: data.confirmPassword }
        });
        sessionStorage.setItem(TOKEN, session.token);
        location.href = homeFor(session.role);
        return;
      }
      if (file === "profile.html") {
        await api("/api/auth/profile", {
          method: "PUT",
          body: { fullName: data.fullName, phone: data.phone, address: data.address || null }
        });
        const photo = form.elements.image && form.elements.image.files[0];
        if (photo) {
          const body = new FormData();
          body.append("image", photo);
          await api("/api/auth/profile/photo", { method: "POST", body: body });
        }
        location.reload();
        return;
      }
      if (file === "booking.html") {
        const payload = {
          roomId: Number(data.roomId),
          checkIn: data.checkIn,
          checkOut: data.checkOut,
          guestCount: Number(data.guestCount),
          specialRequests: data.specialRequests || null
        };
        let booking;
        if (form.dataset.bookingId) {
          booking = await api("/api/bookings/" + form.dataset.bookingId, { method: "PUT", body: payload });
        } else {
          booking = await api("/api/bookings", { method: "POST", idempotencyKey: form.dataset.idem, body: payload });
        }
        location.href = "booking-confirmation.html?bookingId=" + booking.bookingId;
        return;
      }
      if (file === "booking-cancel.html") {
        const id = qs("bookingId");
        if (!id) throw new Error("Open cancellation from your booking.");
        await api("/api/bookings/" + id, { method: "DELETE", body: { reason: data.cancellationReason } });
        location.href = "my-bookings.html";
        return;
      }
      if (file === "staff-booking.html") {
        const customer = String(data.customer || "").trim();
        if (customer.indexOf("@") === -1 && !/^\d+$/.test(customer)) {
          throw new Error("Enter the guest email, or their customer id.");
        }
        const created = await api("/api/bookings", {
          method: "POST",
          idempotencyKey: form.dataset.idem,
          body: {
            roomId: Number(data.roomId),
            customerEmail: customer.indexOf("@") === -1 ? null : customer,
            customerId: customer.indexOf("@") === -1 ? Number(customer) : null,
            checkIn: data.checkIn,
            checkOut: data.checkOut,
            guestCount: Number(data.guestCount),
            specialRequests: data.specialRequests || null
          }
        });
        if (data.status && data.status !== "Pending") {
          await api("/api/bookings/" + created.bookingId, {
            method: "PUT",
            body: {
              checkIn: data.checkIn, checkOut: data.checkOut, guestCount: Number(data.guestCount),
              specialRequests: data.specialRequests || null, status: data.status
            }
          });
        }
        location.href = "booking-confirmation.html?bookingId=" + created.bookingId;
        return;
      }
      if (file === "event-request.html") {
        const created = await api("/api/events", {
          method: "POST",
          body: {
            eventVenueId: Number(data.eventVenueId),
            eventPackageId: data.eventPackageId ? Number(data.eventPackageId) : null,
            eventType: data.eventType,
            eventStart: data.eventStart,
            eventEnd: data.eventEnd,
            guestCount: Number(data.guestCount),
            requestedServices: data.requestedServices || null
          }
        });
        location.href = "events.html?requested=" + created.eventBookingId;
        return;
      }
      if (file === "event-status.html") {
        const id = form.dataset.eventId || qs("eventBookingId");
        await api("/api/events/" + id, {
          method: "PUT",
          body: { status: data.status, estimatedAmount: data.estimatedAmount, notes: data.notes }
        });
        location.href = "event-review.html";
        return;
      }
      if (file === "service-request.html") {
        await api("/api/service-requests", {
          method: "POST",
          body: {
            serviceId: Number(data.serviceId),
            bookingId: data.bookingId ? Number(data.bookingId) : null,
            quantity: Number(data.quantity || 1),
            requestNotes: data.requestNotes || null
          }
        });
        location.href = "services.html";
        return;
      }
      if (file === "payment.html") {
        const bookingId = data.target === "event" ? null : (data.bookingId ? Number(data.bookingId) : null);
        const eventBookingId = data.target === "event" ? (data.eventBookingId ? Number(data.eventBookingId) : null) : null;
        if (!bookingId && !eventBookingId) throw new Error("Open this page from a booking or an event.");
        const payment = await api("/api/payments", {
          method: "POST",
          body: {
            bookingId: bookingId,
            eventBookingId: eventBookingId,
            amount: data.amount,
            method: data.method,
            referenceNumber: data.referenceNumber || null,
            status: "Completed"
          }
        });
        try {
          const invoice = await api("/api/invoices", {
            method: "POST",
            body: { bookingId: payment.bookingId, eventBookingId: payment.eventBookingId }
          });
          location.href = "invoice.html?invoiceId=" + invoice.invoiceId;
        } catch (error) {
          location.href = "payment-status.html";
        }
        return;
      }
      if (file === "room-status.html") {
        const jobs = Object.keys(data).filter(function (key) { return key.indexOf("status-") === 0; }).map(function (key) {
          return api("/api/rooms/" + key.slice(7) + "/status", { method: "PUT", body: { status: data[key] } });
        });
        await Promise.all(jobs);
        location.reload();
        return;
      }
      if (file === "room-form.html") {
        const facilities = new FormData(form).getAll("facility").map(Number);
        const room = await api("/api/rooms", {
          method: "POST",
          body: {
            roomTypeId: Number(data.roomTypeId),
            roomNumber: data.roomNumber,
            description: data.description,
            capacity: Number(data.capacity),
            pricePerNight: data.pricePerNight,
            status: "Available",
            facilityIds: facilities
          }
        });
        const image = form.querySelector('input[type="file"]');
        if (image && image.files[0]) {
          const body = new FormData();
          body.append("image", image.files[0]);
          await api("/api/rooms/" + room.roomId + "/images", { method: "POST", body: body });
        }
        location.href = "rooms.html";
        return;
      }
      if (file === "users.html") {
        const role = form.elements.roleId.options[form.elements.roleId.selectedIndex].textContent;
        await api("/api/admin/users", {
          method: "POST",
          body: {
            fullName: data.fullName, email: data.email, username: data.username,
            password: data.password, role: role
          }
        });
        location.reload();
        return;
      }
      if (file === "policies.html") {
        const jobs = ["cancellation_hours_before_checkin", "cancellation_refund_percent", "tax_percent", "currency_code"]
          .filter(function (key) { return data[key] != null && data[key] !== ""; })
          .map(function (key) {
            return api("/api/admin/policies/" + key, { method: "PUT", body: { policyValue: String(data[key]) } });
          });
        await Promise.all(jobs);
        location.reload();
        return;
      }
    } catch (error) {
      showErrors(form, error);
      document.body.classList.remove("is-busy");
      const bar = document.querySelector(".busy-bar");
      if (bar) bar.remove();
    } finally {
      if (button) button.disabled = false;
    }
  }

  document.addEventListener("submit", function (event) {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;
    if (form.classList.contains("filter-bar")) {
      if (form.querySelector(".is-invalid")) return;
      loadRooms(form).then(function () {
        const chip = document.querySelector(".chips .chip.is-active");
        if (chip) chip.click();
      }).catch(function (error) { showErrors(form, error); });
      return;
    }
    if ((form.getAttribute("method") || "get").toLowerCase() !== "post") return;
    if (event.defaultPrevented) return;
    event.preventDefault();
    submitForm(form);
  });

  document.addEventListener("click", function (event) {
    const button = event.target.closest("[data-action]");
    if (!button || event.defaultPrevented) return;
    const action = button.dataset.action;
    const id = button.dataset.id;
    if ((action === "confirm" || action === "check-in" || action === "check-out" || action === "deactivate") && button.dataset.confirm) {
      if (!window.confirm(button.dataset.confirm)) return;
    }
    const run = action === "confirm"
      ? api("/api/bookings/" + id, {
          method: "PUT",
          body: {
            checkIn: button.dataset.in,
            checkOut: button.dataset.out,
            guestCount: Number(button.dataset.guests),
            status: "Confirmed"
          }
        })
      : action === "check-in"
      ? api("/api/bookings/" + id + "/check-in", { method: "PUT" })
      : action === "check-out"
        ? api("/api/bookings/" + id + "/check-out", { method: "PUT" })
        : action === "deactivate"
          ? api("/api/admin/customers/" + id + "/status", { method: "PUT", body: { accountStatus: "Inactive" } })
          : null;
    if (!run) return;
    run.then(function () { location.reload(); }).catch(function (error) {
      window.alert(error.message);
    });
  });

  document.addEventListener("change", function (event) {
    const select = event.target;
    if (!select.dataset || select.dataset.action !== "service-status") return;
    api("/api/service-requests/" + select.dataset.id, { method: "PUT", body: { status: select.value } })
      .catch(function (error) { window.alert(error.message); });
  });

  document.addEventListener("click", function (event) {
    const contact = event.target.closest("[data-contact-id]");
    if (contact && contact.dataset.read !== "true") {
      api("/api/contact/" + contact.dataset.contactId + "/read", { method: "PUT" }).then(function () {
        contact.dataset.read = "true";
      }).catch(function () { /* keep unread if the desk cannot mark it */ });
      return;
    }
    const item = event.target.closest("[data-action='read-note']");
    if (!item || item.dataset.read === "true") return;
    api("/api/notifications/" + item.dataset.id + "/read", { method: "PUT" }).then(function () {
      item.dataset.read = "true";
    });
  });

  async function boot() {
    if (page() === "logout.html") {
      try { await api("/api/auth/logout", { method: "POST" }); } catch (error) { /* already signed out */ }
      sessionStorage.removeItem(TOKEN);
      document.body.removeAttribute("data-role");
      return;
    }
    let me = null;
    try {
      me = await api("/api/auth/me");
      if (me && me.role && !sessionStorage.getItem(TOKEN)) {
        /* cookie session is enough */
      }
    } catch (error) {
      sessionStorage.removeItem(TOKEN);
    }
    if (me) document.body.dataset.role = roleSlug(me.role);
    else document.body.removeAttribute("data-role");
    const file = page();
    if (!allowed(file, me && me.role, location.pathname)) {
      if (!me) {
        location.href = url("/templates/epic1/login.html") + "?next=" + encodeURIComponent(location.pathname + location.search);
      } else {
        location.href = homeFor(me.role);
      }
      return;
    }
    if (me && (file === "login.html" || file === "register.html")) {
      location.href = homeFor(me.role);
      return;
    }
    const actions = document.querySelector(".header-actions");
    if (me && actions && !actions.querySelector(".js-sign-out")) {
      const link = document.createElement("a");
      link.className = "btn btn-ghost for-user js-sign-out";
      link.href = url("/templates/epic1/logout.html");
      link.textContent = "Sign out";
      actions.appendChild(link);
    }
    paintDeskBar(me);
    document.querySelectorAll("img").forEach(function (image) {
      if (!image.getAttribute("alt")) image.setAttribute("alt", "");
      if (!image.closest(".brand-logo")) image.loading = "lazy";
      image.addEventListener("error", function () {
        if (image.dataset.fallback) return;
        image.dataset.fallback = "1";
        image.src = url("/static/images/logo.jpg");
      });
    });
    if (!localStorage.getItem("hotelhub.cookies") && !document.querySelector(".cookie-banner")) {
      const banner = document.createElement("div");
      banner.className = "cookie-banner";
      banner.setAttribute("role", "dialog");
      banner.setAttribute("aria-label", "Cookies");
      banner.innerHTML = '<p>HotelHUB uses a necessary sign-in cookie so the desk knows who you are. See the <a href="' +
        url("/static/html/cookies.html") + '">cookie policy</a>.</p><button class="btn" type="button">Accept</button>';
      banner.querySelector("button").addEventListener("click", function () {
        localStorage.setItem("hotelhub.cookies", "necessary");
        banner.remove();
      });
      document.body.appendChild(banner);
    }
    try {
      await renderPage(me);
    } catch (error) {
      const host = document.querySelector("main .container") || document.querySelector("main");
      if (host && !document.querySelector(".api-error")) {
        host.insertAdjacentHTML("afterbegin", '<p class="alert alert-error api-error" role="alert">' + esc(error.message) + "</p>");
      }
    }
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", boot);
  else boot();
})();
