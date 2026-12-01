(function (root, factory) {
  const api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  if (typeof document !== "undefined") {
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", () => api.bind(document));
    } else {
      api.bind(document);
    }
  }
  root.HotelHUB = Object.assign(root.HotelHUB || {}, api);
})(typeof globalThis !== "undefined" ? globalThis : this, function () {
  const MOBILE_PREFIXES = new Set(["70", "71", "72", "74", "75", "76", "77", "78"]);
  const AREA_CODES = new Set([
    "11", "21", "23", "24", "25", "26", "27",
    "31", "32", "33", "34", "35", "36", "37", "38",
    "41", "45", "47", "51", "52", "54", "55", "57",
    "63", "65", "66", "67", "81", "91"
  ]);
  const PACKAGE_VENUE = { "1": "1", "2": "1", "3": "2", "4": "3" };
  const VENUE_CAPACITY = { "1": 200, "2": 120, "3": 20 };
  const NAME_PATTERN = /^[\p{Script=Latin}\p{Script=Sinhala}\p{Script=Tamil}][\p{Script=Latin}\p{Script=Sinhala}\p{Script=Tamil}\s.'’-]{0,149}$/u;

  function colomboToday() {
    return new Intl.DateTimeFormat("en-CA", {
      timeZone: "Asia/Colombo",
      year: "numeric",
      month: "2-digit",
      day: "2-digit"
    }).format(new Date());
  }

  function colomboNowLocal() {
    const parts = new Intl.DateTimeFormat("en-GB", {
      timeZone: "Asia/Colombo",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23"
    }).formatToParts(new Date());
    const get = (type) => parts.find((part) => part.type === type).value;
    return get("year") + "-" + get("month") + "-" + get("day") + "T" + get("hour") + ":" + get("minute");
  }

  function addDays(isoDate, days) {
    const date = parseDate(isoDate);
    if (!date) return "";
    date.setUTCDate(date.getUTCDate() + days);
    return date.toISOString().slice(0, 10);
  }

  function parseDate(value) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value || "");
    if (!match) return null;
    const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
    if (date.getUTCFullYear() !== Number(match[1]) || date.getUTCMonth() !== Number(match[2]) - 1 || date.getUTCDate() !== Number(match[3])) {
      return null;
    }
    return date;
  }

  function nightsBetween(start, end) {
    const from = parseDate(start);
    const to = parseDate(end);
    if (!from || !to) return 0;
    return Math.round((to.getTime() - from.getTime()) / 86400000);
  }

  function canonicalPhone(raw) {
    let value = String(raw || "").trim().replace(/[\s().-]/g, "");
    if (!value) return "";
    if (value.startsWith("+")) value = value.slice(1);
    if (value.startsWith("0094")) value = value.slice(4);
    else if (value.startsWith("94") && (value.length === 11 || value.length === 12)) value = value.slice(2);
    if (value.length === 9) value = "0" + value;
    return value;
  }

  function phoneMessage(value, required) {
    const trimmed = String(value || "").trim();
    if (!trimmed) return required ? "Enter a Sri Lankan phone number." : "";
    const phone = canonicalPhone(trimmed);
    if (!/^0\d{9}$/.test(phone)) {
      return "Use a 10-digit Sri Lankan number, such as 077 123 4567 or 011 234 5678.";
    }
    const prefix = phone.slice(1, 3);
    if (prefix.startsWith("7")) {
      if (!MOBILE_PREFIXES.has(prefix)) {
        return "That mobile prefix is not used in Sri Lanka. Use 070, 071, 072, 074, 075, 076, 077, or 078.";
      }
      return "";
    }
    if (!AREA_CODES.has(prefix)) {
      return "That is not a Sri Lankan area code. Colombo is 011, Kandy is 081, and Galle is 091.";
    }
    return "";
  }

  function nameMessage(value, required) {
    const trimmed = String(value || "").trim().replace(/\s+/g, " ");
    if (!trimmed) return required ? "Enter the full name." : "";
    const letters = trimmed.match(/\p{L}/gu) || [];
    if (letters.length < 2 || trimmed.length > 150 || !NAME_PATTERN.test(trimmed)) {
      return "Enter the name in English, Sinhala, or Tamil. Initials such as W. A. S. Perera are fine.";
    }
    return "";
  }

  function emailMessage(value, required) {
    const trimmed = String(value || "").trim();
    if (!trimmed) return required ? "Enter an email address." : "";
    if (trimmed.length > 150 || !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(trimmed) || trimmed.includes("..")) {
      return "Enter a working email address, such as name@email.com.";
    }
    return "";
  }

  function usernameMessage(value, required) {
    const trimmed = String(value || "").trim();
    if (!trimmed) return required ? "Choose a username." : "";
    if (!/^[A-Za-z][A-Za-z0-9._]{2,29}$/.test(trimmed)) {
      return "Use 3 to 30 characters, starting with a letter. Digits, dots, and underscores are allowed.";
    }
    return "";
  }

  function passwordIssues(value) {
    const issues = [];
    if (String(value || "").length < 8) issues.push("length");
    if (!/[A-Za-z]/.test(value || "") || !/\d/.test(value || "")) issues.push("mix");
    return issues;
  }

  function passwordMessage(value, required) {
    if (!value) return required ? "Enter a password." : "";
    const issues = passwordIssues(value);
    if (issues.includes("length") || issues.includes("mix")) {
      return "Use at least 8 characters, including a letter and a number.";
    }
    if (String(value).length > 64) return "Use a password of 64 characters or fewer.";
    return "";
  }

  function moneyMessage(value, required, options) {
    const settings = options || {};
    const trimmed = String(value ?? "").trim();
    if (!trimmed) return required ? "Enter an amount in Sri Lankan rupees." : "";
    if (!/^\d+(\.\d{1,2})?$/.test(trimmed.replace(/,/g, ""))) {
      return "Enter the amount in rupees, with at most two decimal places.";
    }
    const amount = Number(trimmed.replace(/,/g, ""));
    if (settings.allowZero ? amount < 0 : amount <= 0) {
      return settings.allowZero ? "The amount cannot be negative." : "Enter an amount greater than zero.";
    }
    if (settings.max != null && amount > settings.max) {
      return "That amount is above the allowed limit of LKR " + formatLkr(settings.max) + ".";
    }
    return "";
  }

  function formatLkr(amount) {
    return new Intl.NumberFormat("en-LK", { maximumFractionDigits: 0 }).format(amount);
  }

  function selectedOption(select) {
    if (!select || select.selectedIndex < 0) return null;
    return select.options[select.selectedIndex];
  }

  function capacityFor(form) {
    const room = form.elements.roomId;
    const venue = form.elements.eventVenueId;
    const roomOption = room && room.tagName === "SELECT" ? selectedOption(room) : null;
    const venueOption = venue && venue.tagName === "SELECT" ? selectedOption(venue) : null;
    if (roomOption && roomOption.dataset.capacity) return Number(roomOption.dataset.capacity);
    if (venueOption && venueOption.dataset.capacity) return Number(venueOption.dataset.capacity);
    if (venue && VENUE_CAPACITY[venue.value]) return VENUE_CAPACITY[venue.value];
    const guests = form.elements.guestCount;
    if (guests && guests.max) return Number(guests.max);
    if (form.dataset.capacity) return Number(form.dataset.capacity);
    return null;
  }

  function nightlyRate(form) {
    const room = form.elements.roomId;
    const roomOption = room && room.tagName === "SELECT" ? selectedOption(room) : null;
    if (roomOption && roomOption.dataset.price) return Number(roomOption.dataset.price);
    if (form.dataset.nightly) return Number(form.dataset.nightly);
    return null;
  }

  function stayMessage(checkIn, checkOut, bothRequired) {
    if (!checkIn && !checkOut) return bothRequired ? "Choose a check-in and check-out date." : "";
    if (!checkIn || !checkOut) return "Choose both a check-in date and a check-out date.";
    if (!parseDate(checkIn) || !parseDate(checkOut)) return "Those dates are not valid.";
    const today = colomboToday();
    if (checkIn < today) return "Check-in cannot be before today in Sri Lanka.";
    if (checkIn > addDays(today, 365)) return "Rooms can be booked up to 365 days ahead.";
    if (checkOut <= checkIn) return "Check-out must be later than check-in.";
    if (nightsBetween(checkIn, checkOut) > 30) return "A stay on this form can be at most 30 nights.";
    return "";
  }

  function markRules(form, password) {
    form.querySelectorAll("[data-rule]").forEach((item) => {
      const issues = passwordIssues(password);
      const met = password && !issues.includes(item.dataset.rule);
      item.classList.toggle("is-met", Boolean(met));
    });
  }

  function fieldOf(input) {
    return input.closest(".form-field") || input.closest(".choice") || input.parentElement;
  }

  function clearField(input) {
    const field = fieldOf(input);
    if (!field) return;
    field.classList.remove("is-invalid");
    const error = field.querySelector(".field-error");
    if (error) error.remove();
    input.removeAttribute("aria-invalid");
  }

  function showFieldError(input, message) {
    const field = fieldOf(input);
    if (!field) return;
    field.classList.add("is-invalid");
    let error = field.querySelector(".field-error");
    if (!error) {
      error = document.createElement("p");
      error.className = "field-error";
      field.appendChild(error);
    }
    error.textContent = message;
    input.setAttribute("aria-invalid", "true");
  }

  function showFormAlert(form, message) {
    const alert = form.querySelector(".alert-error");
    if (!alert) return;
    const title = alert.querySelector("strong");
    const detail = alert.querySelector("p");
    if (title) title.textContent = "Please correct this form.";
    if (detail) detail.textContent = message;
    alert.hidden = false;
  }

  function hideFormAlert(form) {
    const alert = form.querySelector(".alert-error");
    if (alert) alert.hidden = true;
  }

  function validateControl(form, input) {
    if (!input || input.disabled || input.type === "hidden" || input.type === "file" && !input.files) return "";
    const value = input.type === "checkbox" || input.type === "radio" ? input : input.value;
    const required = input.required;

    if (input.name === "phone" || input.type === "tel") return phoneMessage(input.value, required);
    if (input.name === "fullName" || (input.name === "name" && input.type === "text")) return nameMessage(input.value, required);
    if (input.type === "email" || input.name === "email") return emailMessage(input.value, required);
    if (input.name === "username") return usernameMessage(input.value, required);
    if (input.name === "identity") {
      const identity = String(input.value || "").trim();
      if (!identity) return "Enter the email or username for the account.";
      return identity.includes("@") ? emailMessage(identity, true) : usernameMessage(identity, true);
    }
    if (input.name === "password" && input.autocomplete !== "current-password") {
      const message = passwordMessage(input.value, required);
      if (message) return message;
      const username = form.elements.username && form.elements.username.value;
      const email = form.elements.email && form.elements.email.value;
      if (username && input.value.toLowerCase() === username.toLowerCase()) return "Do not use your username as the password.";
      if (email && input.value.toLowerCase() === email.toLowerCase()) return "Do not use your email address as the password.";
    }
    if (input.name === "password" && input.autocomplete === "current-password" && required && !input.value) {
      return "Enter your password.";
    }
    if (input.name === "confirmPassword") {
      if (required && !input.value) return "Confirm the password.";
      if (input.value !== (form.elements.password ? form.elements.password.value : "")) return "The two passwords do not match.";
    }
    if (input.name === "address" && String(input.value || "").trim()) {
      const address = input.value.trim();
      if (address.length < 5 || !/\p{L}/u.test(address)) return "Enter a street and a Sri Lankan town or city.";
    }
    if (input.name === "roomNumber") {
      if (required && !input.value.trim()) return "Enter the room number.";
      if (input.value && !/^[0-9]{2,4}[A-Za-z]?$/.test(input.value.trim())) return "Use the room number as digits, such as 201 or 201A.";
    }
    if (input.name === "pricePerNight") return moneyMessage(input.value, required, { max: 1000000 });
    if (input.name === "estimatedAmount") return moneyMessage(input.value, required, { allowZero: true, max: 50000000 });
    if (input.name === "amount") return moneyMessage(input.value, required, { max: 50000000 });
    if (input.name === "maxPrice" && String(input.value || "").trim()) return moneyMessage(input.value, false, { allowZero: true, max: 1000000 });
    if (input.name === "cancellation_refund_percent" || input.name === "tax_percent") {
      const number = Number(input.value);
      if (!Number.isInteger(number) || number < 0 || number > 100) return "Enter a whole number from 0 to 100.";
    }
    if (input.name === "cancellation_hours_before_checkin") {
      const number = Number(input.value);
      if (!Number.isInteger(number) || number < 0 || number > 720) return "Enter the window in whole hours, up to 720.";
    }
    if (input.name === "currency_code" && input.value.trim().toUpperCase() !== "LKR") {
      return "This hotel bills in LKR.";
    }
    if (input.name === "quantity") {
      const number = Number(input.value);
      if (!Number.isInteger(number) || number < 1 || number > 20) return "Enter a quantity from 1 to 20.";
    }
    if (input.name === "cancellationReason") {
      if (input.value.trim().length < 10) return "Give a short reason, at least 10 characters.";
    }
    if (input.name === "message") {
      if (required && input.value.trim().length < 10) return "Write a message of at least 10 characters.";
    }
    if (input.name === "referenceNumber") {
      const method = form.elements.method ? form.elements.method.value : "";
      const reference = input.value.trim();
      if ((method === "Card" || method === "Bank Transfer" || method === "Online") && !reference) {
        return "Enter the receipt or transfer reference. Do not type the card number.";
      }
      if (/^\d{13,19}$/.test(reference.replace(/\s/g, ""))) {
        return "Do not enter a card number. Use the bank or receipt reference instead.";
      }
    }
    if (input.type === "checkbox" && input.name === "terms" && input.required && !input.checked) {
      return "Agree to the booking and cancellation rules to continue.";
    }
    if (input.type === "file" && input.files && input.files[0]) {
      const file = input.files[0];
      const allowed = ["image/jpeg", "image/png", "image/webp", "image/gif"];
      if (!allowed.includes(file.type)) return "Use a JPG, PNG, WEBP, or GIF image.";
      if (file.size > 5 * 1024 * 1024) return "Use an image smaller than 5 MB.";
    }
    if (input.type === "number" && String(input.value || "").trim() !== "") {
      const number = Number(input.value);
      if (!Number.isFinite(number)) return "Enter a number.";
      if (input.min !== "" && number < Number(input.min)) return "Enter a value of at least " + input.min + ".";
      if (input.max !== "" && number > Number(input.max)) return "Enter a value of at most " + input.max + ".";
    }
    if (required) {
      if (input.type === "checkbox" && !input.checked) {
        return input.name === "terms" ? "Agree to the booking and cancellation rules to continue." : "Choose this option to continue.";
      }
      if (input.type === "radio") {
        const chosen = form.querySelector('input[type="radio"][name="' + input.name + '"]:checked');
        if (!chosen) return "Choose an option.";
      } else if (input.type !== "checkbox" && input.type !== "file" && !String(input.value || "").trim()) {
        return "Fill in this field.";
      }
    }
    return "";
  }

  function validateStay(form, errors) {
    const checkIn = form.elements.checkIn;
    const checkOut = form.elements.checkOut;
    if (!checkIn || !checkOut) return;
    const required = checkIn.required || checkOut.required || checkIn.value || checkOut.value;
    const message = stayMessage(checkIn.value, checkOut.value, required && (checkIn.required || checkOut.required));
    if (message) errors.push({ input: checkOut.value ? checkOut : checkIn, message: message });
  }

  function validateGuests(form, errors) {
    const guests = form.elements.guestCount;
    if (!guests) return;
    if (guests.value === "") {
      if (guests.required) errors.push({ input: guests, message: "Enter the number of guests." });
      return;
    }
    const count = Number(guests.value);
    if (!Number.isInteger(count) || count < 1) {
      errors.push({ input: guests, message: "Enter the number of guests as a whole number." });
      return;
    }
    const capacity = capacityFor(form);
    if (capacity && count > capacity) {
      errors.push({ input: guests, message: "This room or venue sleeps " + capacity + " guests." });
    }
  }

  function validateEvent(form, errors) {
    const start = form.elements.eventStart;
    const end = form.elements.eventEnd;
    if (start && end && (start.value || end.value || start.required)) {
      if (!start.value || !end.value) {
        errors.push({ input: end.value ? start : end, message: "Choose when the event starts and ends." });
      } else if (start.value <= colomboNowLocal()) {
        errors.push({ input: start, message: "The event must start later than now in Sri Lanka." });
      } else if (end.value <= start.value) {
        errors.push({ input: end, message: "The event must end after it starts." });
      }
    }
    const venue = form.elements.eventVenueId;
    const pack = form.elements.eventPackageId;
    if (venue && pack && pack.value) {
      const option = selectedOption(pack);
      const allowed = (option && option.dataset.venue) || PACKAGE_VENUE[pack.value];
      if (allowed && allowed !== venue.value) {
        errors.push({ input: pack, message: "That package is not offered at the selected venue." });
      }
    }
  }

  function validateForm(form) {
    const errors = [];
    const seen = new Set();
    Array.from(form.elements).forEach((input) => {
      if (!input.name || input.type === "submit" || input.type === "button" || seen.has(input.name + ":" + input.type)) return;
      if (input.type === "radio" && !input.checked) return;
      seen.add(input.name + ":" + input.type);
      if (input.name === "checkIn" || input.name === "checkOut" || input.name === "guestCount" || input.name === "eventStart" || input.name === "eventEnd" || input.name === "eventPackageId") return;
      const message = validateControl(form, input);
      if (message) errors.push({ input: input, message: message });
    });
    validateStay(form, errors);
    validateGuests(form, errors);
    validateEvent(form, errors);
    return errors;
  }

  function applyErrors(form, errors) {
    errors.forEach((error) => showFieldError(error.input, error.message));
    if (errors.length) {
      showFormAlert(form, errors[0].message);
      if (errors[0].input && errors[0].input.focus) errors[0].input.focus();
    } else {
      hideFormAlert(form);
    }
    return errors.length === 0;
  }

  function refreshQuote(form) {
    const rate = nightlyRate(form);
    const checkIn = form.elements.checkIn;
    const checkOut = form.elements.checkOut;
    if (!rate || !checkIn || !checkOut) return;
    const nights = nightsBetween(checkIn.value, checkOut.value);
    const valid = nights > 0;
    const total = valid ? rate * nights : 0;
    const summary = form.closest(".booking-layout, .room-detail, .page") || document;
    const nightsNode = summary.querySelector("[data-quote='nights']");
    const totalNode = summary.querySelector("[data-quote='total']");
    const heading = summary.querySelector(".stay-summary h2");
    if (nightsNode) nightsNode.textContent = valid ? String(nights) : "—";
    if (totalNode) totalNode.textContent = valid ? "LKR " + formatLkr(total) : "—";
    if (heading && valid) heading.textContent = "LKR " + formatLkr(total);
    const panel = form.closest(".price-panel");
    if (panel) {
      let quote = panel.querySelector("[data-quote='panel']");
      if (!quote) {
        quote = document.createElement("p");
        quote.dataset.quote = "panel";
        quote.className = "hint";
        form.insertBefore(quote, form.querySelector(".btn"));
      }
      quote.textContent = valid ? nights + (nights === 1 ? " night" : " nights") + " · LKR " + formatLkr(total) : "Choose dates to see the stay total.";
    }
  }

  function cardMatches(card, filters) {
    if (card.dataset.status === "maintenance" && filters.openOnly) return false;
    if (filters.type && card.dataset.type !== filters.type) return false;
    if (filters.sea && card.dataset.view !== "sea") return false;
    if (filters.family && card.dataset.type !== "Family") return false;
    if (filters.guests && Number(card.dataset.capacity) < filters.guests) return false;
    if (filters.maxPrice != null && Number(card.dataset.price) > filters.maxPrice) return false;
    return true;
  }

  function readCardData(card) {
    if (card.dataset.price) return;
    const title = (card.querySelector("h3") || {}).textContent || "";
    const type = title.split("·")[1] ? title.split("·")[1].trim() : "";
    const pill = (card.querySelector(".pill") || {}).textContent || "";
    const priceText = (card.querySelector(".price") || {}).textContent || "";
    const price = Number(priceText.replace(/[^\d]/g, ""));
    card.dataset.type = type;
    card.dataset.capacity = String(parseInt(pill, 10) || "");
    card.dataset.price = String(price || "");
    card.dataset.status = card.querySelector(".badge-maintenance") ? "maintenance" : "available";
    card.dataset.view = /sea view/i.test(card.textContent) ? "sea" : "";
  }

  function applyRoomList(form) {
    const grid = document.querySelector(".room-grid");
    if (!grid || !form) return;
    document.querySelectorAll(".room-card").forEach(readCardData);
    const activeChip = document.querySelector(".chips .chip.is-active");
    const chip = activeChip ? activeChip.dataset.filter : "open";
    const maxRaw = form.elements.maxPrice ? form.elements.maxPrice.value.trim() : "";
    const filters = {
      openOnly: chip !== "sea",
      sea: chip === "sea",
      family: chip === "family",
      type: form.elements.roomType ? form.elements.roomType.value : "",
      guests: form.elements.guestCount && form.elements.guestCount.value ? Number(form.elements.guestCount.value) : 0,
      maxPrice: maxRaw ? Number(maxRaw) : null
    };
    if (filters.family) filters.type = "Family";
    let shown = 0;
    document.querySelectorAll(".room-grid .room-card").forEach((card) => {
      const visible = cardMatches(card, filters);
      card.hidden = !visible;
      if (visible) shown += 1;
    });
    let empty = document.querySelector(".room-empty");
    if (!empty) {
      empty = document.createElement("p");
      empty.className = "empty-state room-empty";
      grid.after(empty);
    }
    empty.hidden = shown !== 0;
    empty.textContent = "No rooms match those guests, type, or price. Room 402 stays hidden while it is in maintenance.";
  }

  function prepareDates(form) {
    const today = colomboToday();
    const latest = addDays(today, 365);
    const checkIn = form.elements.checkIn;
    const checkOut = form.elements.checkOut;
    if (checkIn) {
      checkIn.min = today;
      checkIn.max = latest;
      if (checkIn.value && checkIn.value < today) {
        checkIn.value = checkIn.required ? today : "";
      }
    }
    if (checkOut) {
      const start = checkIn && checkIn.value ? checkIn.value : today;
      checkOut.min = addDays(start, 1);
      checkOut.max = addDays(latest, 30);
      if (checkOut.value && (checkOut.value <= start || checkOut.value < today)) {
        checkOut.value = checkOut.required || (checkIn && checkIn.value) ? addDays(start, 1) : "";
      }
    }
    ["eventStart", "eventEnd"].forEach((name) => {
      const input = form.elements[name];
      if (!input) return;
      input.min = colomboNowLocal();
      if (input.value && input.value <= colomboNowLocal() && input.required) {
        input.value = "";
      }
    });
  }

  function ensureAlert(form) {
    if (form.querySelector(".alert-error")) return;
    const alert = document.createElement("div");
    alert.className = "alert alert-error";
    alert.setAttribute("role", "alert");
    alert.hidden = true;
    alert.innerHTML = "<div><strong>Please correct this form.</strong><p></p></div>";
    const anchor = form.querySelector(".form-field, .form-grid, .form-actions, button[type='submit']");
    if (anchor) form.insertBefore(alert, anchor);
    else form.prepend(alert);
  }

  function onSubmit(event) {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;
    prepareDates(form);
    const errors = validateForm(form);
    Array.from(form.elements).forEach((input) => {
      if (input.name) clearField(input);
    });
    const ok = applyErrors(form, errors);
    if (!ok) {
      event.preventDefault();
      event.stopImmediatePropagation();
      return;
    }
    if (form.elements.cancellationReason && !window.confirm("Cancel this booking? The hotel refund rule will be applied.")) {
      event.preventDefault();
      return;
    }
    if (form.classList.contains("filter-bar") && document.querySelector(".room-card")) {
      event.preventDefault();
      applyRoomList(form);
    }
  }

  function bind(doc) {
    doc.querySelectorAll("form").forEach((form) => {
      form.setAttribute("novalidate", "");
      ensureAlert(form);
      prepareDates(form);
      refreshQuote(form);
      form.addEventListener("submit", onSubmit);
      form.addEventListener("input", (event) => {
        if (event.target && event.target.name) clearField(event.target);
        if (event.target && event.target.name === "password") markRules(form, event.target.value);
        refreshQuote(form);
      });
      form.addEventListener("change", () => refreshQuote(form));
    });

    doc.querySelectorAll(".chips .chip").forEach((chip) => {
      const label = chip.textContent.trim().toLowerCase();
      if (!chip.dataset.filter) {
        if (label.includes("sea")) chip.dataset.filter = "sea";
        else if (label.includes("family")) chip.dataset.filter = "family";
        else chip.dataset.filter = "open";
      }
      chip.addEventListener("click", () => {
        doc.querySelectorAll(".chips .chip").forEach((item) => {
          item.classList.toggle("is-active", item === chip);
          item.setAttribute("aria-pressed", item === chip ? "true" : "false");
        });
        const form = doc.querySelector(".filter-bar");
        if (form) applyRoomList(form);
      });
    });

    const params = new URLSearchParams(doc.defaultView ? doc.defaultView.location.search : "");
    const catalogue = doc.querySelector(".filter-bar");
    if (catalogue && doc.querySelector(".room-card")) {
      ["checkIn", "checkOut", "guestCount", "roomType", "maxPrice"].forEach((name) => {
        if (params.has(name) && catalogue.elements[name]) catalogue.elements[name].value = params.get(name);
      });
      if (params.toString()) {
        const errors = validateForm(catalogue);
        if (!errors.length) applyRoomList(catalogue);
        else applyErrors(catalogue, errors);
      }
    }

    doc.querySelectorAll("[data-confirm]").forEach((button) => {
      button.addEventListener("click", (event) => {
        if (!window.confirm(button.dataset.confirm)) event.preventDefault();
      });
    });
  }

  return {
    bind: bind,
    phoneMessage: phoneMessage,
    nameMessage: nameMessage,
    emailMessage: emailMessage,
    usernameMessage: usernameMessage,
    passwordMessage: passwordMessage,
    stayMessage: stayMessage,
    moneyMessage: moneyMessage,
    canonicalPhone: canonicalPhone,
    colomboToday: colomboToday
  };
});
