(() => {
  const repo = "moussaram/RAM-IA";
  const targets = {
    deb: { id: "linux-deb", name: "ram-ia-linux-x64.deb" },
    rpm: { id: "linux-rpm", name: "ram-ia-linux-x64.rpm" },
    tar: { id: "linux-tar", name: "ram-ia-linux-x64.tar.gz" },
  };
  const version = document.getElementById("linux-release-version");
  const date = document.getElementById("linux-release-date");
  const status = document.getElementById("linux-release-status");
  const disable = link => { link.href = "#"; link.classList.add("disabled"); link.setAttribute("aria-disabled", "true"); link.tabIndex = -1; };
  const enable = (link, url) => { link.href = url; link.classList.remove("disabled"); link.removeAttribute("aria-disabled"); link.removeAttribute("tabindex"); };
  Object.values(targets).forEach(item => { const link = document.getElementById(item.id); if (link) disable(link); });
  fetch(`https://api.github.com/repos/${repo}/releases/latest`, { headers: { Accept: "application/vnd.github+json" } })
    .then(response => { if (!response.ok) throw new Error("Aucune release"); return response.json(); })
    .then(release => {
      const assets = new Map((release.assets || []).map(asset => [asset.name, asset.browser_download_url]));
      let count = 0;
      Object.values(targets).forEach(item => {
        const link = document.getElementById(item.id);
        if (link && assets.has(item.name)) { enable(link, assets.get(item.name)); count += 1; }
      });
      if (version) version.textContent = release.tag_name || "Version publiée";
      if (date) date.textContent = release.published_at ? new Date(release.published_at).toLocaleDateString("fr-FR") : "Date non renseignée";
      if (status) status.textContent = count ? `${count} format(s) disponible(s). Téléchargez le paquet correspondant à votre distribution.` : "Cette release ne contient pas encore les paquets Linux attendus.";
    })
    .catch(() => {
      if (version) version.textContent = "Pas encore publiée";
      if (date) date.textContent = "En attente de la première release Linux";
      if (status) status.textContent = "Les paquets Linux seront téléchargeables ici dès qu’une version officielle aura été compilée et publiée.";
    });
})();
