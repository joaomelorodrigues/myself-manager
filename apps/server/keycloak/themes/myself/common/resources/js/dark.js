// Always dark, like the app: Keycloak's own script follows the computer's setting, this keeps it dark.
const root = document.documentElement;
const dark = () => {
  if (!root.classList.contains("pf-v5-theme-dark")) root.classList.add("pf-v5-theme-dark");
};
dark();
new MutationObserver(dark).observe(root, { attributes: true, attributeFilter: ["class"] });
