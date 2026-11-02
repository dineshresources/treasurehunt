// ---------- Theme (saved in the browser, applied on every page) ----------
(function applySavedTheme() {
  const saved = localStorage.getItem("theme") || "light";
  document.documentElement.setAttribute("data-theme", saved);
})();

function toggleTheme() {
  const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
  document.documentElement.setAttribute("data-theme", next);
  localStorage.setItem("theme", next);
  document.querySelectorAll(".theme-toggle").forEach(b => b.textContent = next === "dark" ? "☀️" : "🌙");
}

function themeIcon() {
  return document.documentElement.getAttribute("data-theme") === "dark" ? "☀️" : "🌙";
}

// ---------- API helper ----------
async function api(url, method = "GET", body = null) {
  const opts = { method, headers: {}, credentials: "same-origin" };
  if (body !== null) {
    opts.headers["Content-Type"] = "application/json";
    opts.body = JSON.stringify(body);
  }
  const res = await fetch(url, opts);
  let data = null;
  try { data = await res.json(); } catch (e) { /* empty body */ }
  if (res.status === 401 && !url.startsWith("/api/auth/")) {
    window.location.href = "/index.html";
    throw new Error("Not logged in");
  }
  if (!res.ok) {
    throw new Error((data && data.error) || "Request failed (" + res.status + ")");
  }
  return data;
}

// ---------- Navbar (call renderNavbar('home') etc. on each page) ----------
async function renderNavbar(active) {
  let me;
  try {
    me = await api("/api/auth/me");
  } catch (e) {
    return null;
  }
  const links = [
    ["home", "Home", "/home.html"],
    ["leaderboard", "Leaderboard", "/leaderboard.html"],
    ["friends", "Friends", "/friends.html"],
    ["teams", "Teams", "/teams.html"],
    ["profile", "Profile", "/profile.html"]
  ];
  const nav = document.getElementById("navbar");
  nav.className = "navbar";
  nav.innerHTML = `
    <div class="brand">🗺️ Treasure<span>Hunt</span></div>
    <div class="nav-links">
      ${links.map(l => `<a href="${l[2]}" id="nav-${l[0]}" class="${l[0] === active ? "active" : ""}">${l[1]}</a>`).join("")}
    </div>
    <div class="nav-right">
      <span id="nav-user" style="color:var(--muted);font-weight:600;">${me.inGameName}</span>
      <button class="theme-toggle" onclick="toggleTheme()">${themeIcon()}</button>
      <button class="btn btn-ghost btn-sm" onclick="logout()">Logout</button>
    </div>`;
      try {
    const f = await api("/api/friends");
    if (f.incoming.length > 0) {
      document.getElementById("nav-friends")
        .insertAdjacentHTML("beforeend", `<span class="badge-count">${f.incoming.length}</span>`);
    }
  } catch (e) { /* ignore */ }

    if (!window.__presenceTimer) {
    window.__presenceTimer = setInterval(() => api("/api/auth/me").catch(() => {}), 10000);
  }
  return me;
}

async function logout() {
  try { await api("/api/auth/logout", "POST"); } catch (e) {}
  window.location.href = "/index.html";
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}