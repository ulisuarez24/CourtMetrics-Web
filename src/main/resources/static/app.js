const playerRows = document.querySelector("#player-rows");
const firstSelect = document.querySelector("#first-player");
const secondSelect = document.querySelector("#second-player");
const compareButton = document.querySelector("#compare-button");
const playerDialog = document.querySelector("#player-dialog");
const playerForm = document.querySelector("#player-form");
const formError = document.querySelector("#form-error");
const toast = document.querySelector("#toast");

let players = [];
let toastTimer;

async function apiRequest(url, options = {}) {
    const response = await fetch(url, {
        ...options,
        headers: { "Content-Type": "application/json", ...(options.headers || {}) }
    });

    if (!response.ok) {
        let message = "Something went wrong. Please try again.";
        try {
            const errorBody = await response.json();
            message = errorBody.detail || errorBody.message || message;
        } catch (_) {
            // Keep the general message if the server response is not JSON.
        }
        throw new Error(message);
    }

    if (response.status === 204) return null;
    return response.json();
}

async function refreshDashboard() {
    try {
        const [playerData, averages] = await Promise.all([
            apiRequest("/api/players"),
            apiRequest("/api/averages")
        ]);
        players = playerData;
        renderRoster();
        renderAverages(averages);
        renderPlayerSelects();
    } catch (error) {
        showToast(`Could not load CourtMetrics: ${error.message}`, true);
    }
}

function renderAverages(averages) {
    document.querySelector("#roster-size").textContent = averages.playerCount;
    document.querySelector("#avg-points").textContent = formatAverage(averages.points);
    document.querySelector("#avg-rebounds").textContent = formatAverage(averages.rebounds);
    document.querySelector("#avg-assists").textContent = formatAverage(averages.assists);
    document.querySelector("#roster-count").textContent =
        `${averages.playerCount} ${averages.playerCount === 1 ? "PLAYER" : "PLAYERS"}`;
}

function formatAverage(value) {
    return Number(value).toFixed(1);
}

function renderRoster() {
    playerRows.replaceChildren();
    document.querySelector("#empty-roster").classList.toggle("hidden", players.length > 0);

    players.forEach((player, index) => {
        const row = document.createElement("tr");
        const initials = player.name.trim().split(/\s+/).slice(0, 2)
            .map((part) => part[0]?.toUpperCase() || "").join("");
        const profile = Math.max(20, Math.min(100, Math.round((player.points / 30) * 100)));

        row.innerHTML = `
            <td><div class="player-cell">
                <span class="avatar player-avatar color-${index % 4}">${escapeHtml(initials)}</span>
                <span><strong>${escapeHtml(player.name)}</strong><small>Roster player</small></span>
            </div></td>
            <td class="stat-number">${player.points}</td>
            <td class="stat-number">${player.rebounds}</td>
            <td class="stat-number">${player.assists}</td>
            <td><span class="profile-bar" aria-label="Scoring profile ${profile}%"><span style="width:${profile}%"></span></span></td>`;
        playerRows.append(row);
    });
}

function escapeHtml(value) {
    return String(value).replace(/[&<>"']/g, (character) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[character]);
}

function renderPlayerSelects() {
    const previousFirst = firstSelect.value;
    const previousSecond = secondSelect.value;
    [firstSelect, secondSelect].forEach((select) => {
        select.replaceChildren();
        const placeholder = document.createElement("option");
        placeholder.value = "";
        placeholder.textContent = players.length >= 2 ? "Select a player" : "Add two players to compare";
        placeholder.disabled = true;
        placeholder.selected = true;
        select.append(placeholder);

        players.forEach((player) => {
            const option = document.createElement("option");
            option.value = player.id;
            option.textContent = player.name;
            select.append(option);
        });
        select.disabled = players.length < 2;
    });

    if (players.some((player) => String(player.id) === previousFirst)) firstSelect.value = previousFirst;
    if (players.some((player) => String(player.id) === previousSecond)) secondSelect.value = previousSecond;
    compareButton.disabled = players.length < 2;
    compareButton.style.opacity = players.length < 2 ? ".55" : "1";
}

function renderComparison(result) {
    const target = document.querySelector("#comparison-result");
    const placeholder = document.querySelector("#compare-placeholder");
    target.replaceChildren();
    placeholder.classList.add("hidden");
    target.classList.remove("hidden");

    const names = document.createElement("div");
    names.className = "result-names";
    names.innerHTML = `<span>${escapeHtml(result.firstPlayer.name)}</span><span>VS</span><span>${escapeHtml(result.secondPlayer.name)}</span>`;
    target.append(names);

    [result.points, result.rebounds, result.assists].forEach((stat) => {
        const row = document.createElement("div");
        row.className = "leader-row";
        const leaderName = stat.leader === "tie"
            ? "Tied"
            : stat.leader === "first" ? result.firstPlayer.name : result.secondPlayer.name;
        const firstClass = stat.leader === "first" ? "value-chip winner" : "value-chip";
        const secondClass = stat.leader === "second" ? "value-chip winner" : "value-chip";
        row.innerHTML = `
            <span class="leader-label">${escapeHtml(stat.category)}</span>
            <span class="leader-name">${escapeHtml(leaderName)}</span>
            <span class="leader-values">
                <span class="${firstClass}">${stat.firstValue}</span>
                <span>to</span>
                <span class="${secondClass}">${stat.secondValue}</span>
                <span>${escapeHtml(result.firstPlayer.name)} vs ${escapeHtml(result.secondPlayer.name)}</span>
            </span>`;
        target.append(row);
    });
}

function showToast(message, isError = false) {
    clearTimeout(toastTimer);
    toast.textContent = message;
    toast.classList.toggle("error", isError);
    toast.classList.add("show");
    toastTimer = setTimeout(() => toast.classList.remove("show"), 3200);
}

document.querySelector("#open-player-form").addEventListener("click", () => {
    formError.classList.add("hidden");
    playerDialog.showModal();
    document.querySelector("#player-name").focus();
});

function closePlayerDialog() {
    playerDialog.close();
    playerForm.reset();
    formError.classList.add("hidden");
}

document.querySelector("#close-player-form").addEventListener("click", closePlayerDialog);
document.querySelector("#cancel-player-form").addEventListener("click", closePlayerDialog);

playerDialog.addEventListener("click", (event) => {
    if (event.target === playerDialog) closePlayerDialog();
});

playerForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    formError.classList.add("hidden");
    const formData = new FormData(playerForm);
    const player = {
        name: formData.get("name").trim(),
        points: Number(formData.get("points")),
        rebounds: Number(formData.get("rebounds")),
        assists: Number(formData.get("assists"))
    };

    try {
        await apiRequest("/api/players", {
            method: "POST",
            body: JSON.stringify(player)
        });
        closePlayerDialog();
        await refreshDashboard();
        showToast(`${player.name} was added to the roster.`);
    } catch (error) {
        formError.textContent = error.message;
        formError.classList.remove("hidden");
    }
});

document.querySelector("#compare-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!firstSelect.value || !secondSelect.value) {
        showToast("Select two players to compare.", true);
        return;
    }

    try {
        const params = new URLSearchParams({
            firstId: firstSelect.value,
            secondId: secondSelect.value
        });
        const result = await apiRequest(`/api/compare?${params}`);
        renderComparison(result);
    } catch (error) {
        showToast(error.message, true);
    }
});

refreshDashboard();
