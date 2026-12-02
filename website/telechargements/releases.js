(() => {
  const owner = "moussaram";
  const repo = "RAM-IA";
  const assets = {
    android: ["RAM-IA-Android-debug.apk"],
    windows: [".exe", ".msi"],
    macos: [".dmg"],
    linux: ["RAM-IA-Linux-x86_64.tar.gz"]
  };
  const formatSize = bytes => {
    if (!Number.isFinite(bytes) || bytes <= 0) return "—";
    const units = ["o", "Ko", "Mo", "Go"];
    let value = bytes, index = 0;
    while (value >= 1024 && index < units.length - 1) { value /= 1024; index++; }
    return value.toFixed(index === 0 ? 0 : 1) + " " + units[index];
  };
  const matches = (platform, name) => {
    const lower = name.toLowerCase();
    if (platform === "android") return lower.endsWith(".apk");
    if (platform === "windows") return lower.endsWith(".exe") || lower.endsWith(".msi");
    if (platform === "macos") return lower.endsWith(".dmg");
    if (platform === "linux") return lower.endsWith(".tar.gz") || lower.endsWith(".appimage") || lower.endsWith(".deb") || lower.endsWith(".rpm");
    return false;
  };
  const setUnavailable = (card, message) => {
    const button = card.querySelector("[data-download]");
    button.removeAttribute("href");
    button.classList.add("disabled");
    button.setAttribute("aria-disabled", "true");
    button.textContent = "Téléchargement indisponible";
    card.querySelector("[data-state]").textContent = message;
  };
  async function load() {
    const status = document.getElementById("release-status");
    try {
      const response = await fetch("https://api.github.com/repos/" + owner + "/" + repo + "/releases?per_page=10", {
        headers: { Accept: "application/vnd.github+json" }
      });
      if (response.status === 404) throw new Error("Aucune Release officielle n'a encore été publiée.");
      if (!response.ok) throw new Error("GitHub n'a pas répondu correctement (HTTP " + response.status + ").");
      const releases = await response.json();
      const release = Array.isArray(releases) ? releases.find(item => !item.draft) : null;
      if (!release) throw new Error("Aucune Release officielle n'a encore été publiée.");
      const version = release.tag_name || release.name || "Version publiée";
      for (const platform of Object.keys(assets)) {
        const card = document.querySelector('[data-platform="' + platform + '"]');
        const candidates = (release.assets || []).filter(asset => matches(platform, asset.name));
        const chosen = candidates.find(asset => assets[platform].some(rule => rule.startsWith(".") ? asset.name.toLowerCase().endsWith(rule) : asset.name === rule)) || candidates[0];
        card.querySelector("[data-version]").textContent = version;
        if (!chosen) {
          card.querySelector("[data-size]").textContent = "—";
          setUnavailable(card, "Aucun fichier compatible pour cette plateforme dans cette Release.");
          continue;
        }
        card.querySelector("[data-size]").textContent = formatSize(chosen.size);
        const button = card.querySelector("[data-download]");
        button.href = chosen.browser_download_url;
        button.classList.remove("disabled");
        button.removeAttribute("aria-disabled");
        button.textContent = "↓ Télécharger " + chosen.name;
        button.setAttribute("download", "");
        card.querySelector("[data-state]").textContent = "Publié le " + new Date(release.published_at || release.created_at).toLocaleDateString("fr-FR") + (release.prerelease ? " · version de prépublication" : "");
      }
      status.textContent = "Dernière version publiée : " + version + ". Les fichiers sont servis par GitHub Releases.";
    } catch (error) {
      document.querySelectorAll("[data-platform]").forEach(card => {
        card.querySelector("[data-version]").textContent = "Aucune release détectée";
        setUnavailable(card, error.message);
      });
      status.textContent = error.message + " Les boutons restent désactivés tant qu'un vrai fichier n'est pas disponible.";
    }
  }
  document.addEventListener("DOMContentLoaded", load);
})();