<script lang="ts">
  interface LogoProps {
    size?: 'small' | 'medium' | 'large';
    collapsed?: boolean;
  }

  let { size = 'medium', collapsed = false }: LogoProps = $props();
</script>

<div
  class="logo-container"
  class:small={size === 'small'}
  class:medium={size === 'medium'}
  class:large={size === 'large'}
  class:collapsed
>
  <img
    src={collapsed ? '/AT-Energy-Key-visual.png' : '/MAXiCom_Logo.png'}
    alt={collapsed ? 'AT Energy key visual' : 'MAXiCom logo'}
    class="logo-image"
  />
</div>

<style>
  .logo-container {
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }

  .logo-image {
    display: block;
    max-width: 100%;
    object-fit: contain;
  }

  .logo-container.collapsed {
    width: 48px;
    height: 40px;
    overflow: hidden;
  }

  .logo-container.collapsed .logo-image {
    width: 100%;
    height: 100%;
  }

  .logo-container.small .logo-image {
    height: 30px;
  }

  .logo-container.medium .logo-image {
    height: 45px;
  }

  .logo-container.large .logo-image {
    height: 55px;
  }
</style>
