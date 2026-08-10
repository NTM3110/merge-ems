<script lang="ts">
  import { page } from '$app/stores';
  import Logo from './Logo.svelte';

  let { collapsed = false }: { collapsed?: boolean } = $props();

  interface MenuItem {
    label: string;
    icon: string;
    route: string;
  }

  const menuItems: MenuItem[] = [
    { label: 'Dashboard', icon: 'speedometer2', route: '/dashboard' },
    { label: 'Strings', icon: 'battery-charging', route: '/setting/strings' },
    { label: 'Discharge Calibration', icon: 'activity', route: '/setting/discharge-calibration' },
    { label: 'Asset Management', icon: 'clipboard-data', route: '/setting/asset-management' },
    { label: 'Serial', icon: 'usb-symbol', route: '/setting/serial' },
    { label: 'Network', icon: 'wifi', route: '/setting/network' },
	    { label: 'Email Alerts', icon: 'envelope', route: '/setting/email-alerts' },
    { label: 'Maintenance', icon: 'tools', route: '/setting/maintenance' },
    { label: 'Account', icon: 'person', route: '/setting/account' }
  ];

  const currentPath = $derived($page.url.pathname);
</script>

<div class="sidebar" class:collapsed>
  <div class="sidebar-header">
    <Logo size="small" {collapsed} />
  </div>

  <nav class="menu-list">
    {#each menuItems as item, index}
      {#if index === 1}
        <div class="menu-section-label" class:hidden={collapsed}>SETTING</div>
      {/if}
      <a
        href={item.route}
        class="menu-item"
        class:active={currentPath === item.route || currentPath.startsWith(item.route + '/')}
        aria-label={collapsed ? item.label : undefined}
        title={collapsed ? item.label : undefined}
      >
        <i class="bi bi-{item.icon} menu-icon"></i>
        {#if !collapsed}
          <span class="menu-label">{item.label}</span>
        {/if}
      </a>
    {/each}
  </nav>
</div>

<style>
  .sidebar {
    width: 100%;
    min-width: 100%;
    height: 100%;
    background-color: #f5f5f5;
    display: flex;
    flex-direction: column;
    border-right: 1px solid #e0e0e0;
    transition: width 0.3s ease-in-out, min-width 0.3s ease-in-out;
}

.sidebar.collapsed {
    width: 100%;
    min-width: 100%;
}

/* -------------------------------
   HEADER
-------------------------------- */
.sidebar-header {
    padding: 14px var(--sidebar-padding-x);
    border-bottom: 1px solid #e0e0e0;
    background-color: #ffffff;
    display: flex;
    justify-content: center;
    align-items: center;
}

/* -------------------------------
   MENU LIST
-------------------------------- */
.menu-list {
    flex: 1;
    padding: 6px 0;
    overflow-y: auto;
}

/* section label (SETTING) */
.menu-section-label {
    padding: 14px var(--sidebar-padding-x) 6px;
    font-size: 11px;
    font-weight: 600;
    color: #9ca3af;
    letter-spacing: 0.06em;
}

.sidebar.collapsed .sidebar-header {
    padding: 9px 11px;
}

.menu-section-label.hidden {
    display: none;
}

/* -------------------------------
   MENU ITEM
-------------------------------- */
.menu-item {
    display: flex;
    align-items: center;
    padding: 10px var(--sidebar-padding-x);
    gap: 12px;
    min-width: max-content;
    color: #374151;
    text-decoration: none;
    transition: background-color 0.15s ease, color 0.15s ease;
    border-left: 3px solid transparent;
}

.menu-item:hover {
    background-color: #eeeeee;
    color: var(--primary-color);
}

.menu-item.active {
    background-color: #e3f2fd;
    color: var(--primary-color);
    border-left-color: var(--primary-color);
    font-weight: 500;
}

.sidebar.collapsed .menu-item {
    justify-content: center;
    min-width: 0;
    padding: 10px 0;
    gap: 0;
}

/* -------------------------------
   ICON
-------------------------------- */
.menu-icon {
    font-size: var(--sidebar-icon-size);
    width: 20px;
    text-align: center;
    flex-shrink: 0;
}

/* -------------------------------
   LABEL
-------------------------------- */
.menu-label {
    font-size: var(--sidebar-font-size);
    line-height: 1.2;
    white-space: nowrap;
}
</style>
