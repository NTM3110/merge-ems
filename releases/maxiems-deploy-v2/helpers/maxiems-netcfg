#!/usr/bin/env bash
# Applies one BMS WAN interface through NetworkManager.
# Usage: netcfg.sh <interface> dhcp
#        netcfg.sh <interface> static <address> <mask-or-prefix> <gateway> [dns1] [dns2]
set -euo pipefail

iface="${1:?interface is required}"
mode="${2:?mode is required}"

[[ $EUID -eq 0 ]] || { echo "Network configuration requires the Edge process to run as root." >&2; exit 1; }
[[ "$iface" =~ ^[A-Za-z0-9_.:-]+$ ]] || { echo "Invalid interface name." >&2; exit 2; }
[[ -d "/sys/class/net/$iface" ]] || { echo "Interface not found: $iface" >&2; exit 2; }
command -v nmcli >/dev/null || { echo "NetworkManager (nmcli) is required." >&2; exit 3; }

connection=$(nmcli -t -f NAME,DEVICE connection show --active | awk -F: -v device="$iface" '$2 == device { print $1; exit }')
if [[ -z "$connection" ]]; then
  connection=$(nmcli -t -f NAME,DEVICE connection show | awk -F: -v device="$iface" '$2 == device { print $1; exit }')
fi
if [[ -z "$connection" ]]; then
  connection="bms-$iface"
  nmcli connection add type ethernet ifname "$iface" con-name "$connection" >/dev/null
fi

case "$mode" in
  dhcp)
    [[ $# -eq 2 ]] || { echo "DHCP accepts no additional arguments." >&2; exit 2; }
    nmcli connection modify "$connection" ipv4.method auto ipv4.addresses "" ipv4.gateway "" ipv4.dns "" ipv4.routes ""
    ;;
  static)
    [[ $# -ge 5 && $# -le 7 ]] || { echo "Static requires address, mask/prefix, gateway, and up to two DNS servers." >&2; exit 2; }
    address="$3"
    mask="$4"
    gateway="$5"
    if [[ "$mask" == *.* ]]; then
      IFS=. read -r a b c d <<< "$mask"
      declare -A prefix=([255]=8 [254]=7 [252]=6 [248]=5 [240]=4 [224]=3 [192]=2 [128]=1 [0]=0)
      [[ -n "${prefix[$a]:-}" && -n "${prefix[$b]:-}" && -n "${prefix[$c]:-}" && -n "${prefix[$d]:-}" ]] || { echo "Invalid subnet mask." >&2; exit 2; }
      mask=$((prefix[$a] + prefix[$b] + prefix[$c] + prefix[$d]))
    fi
    [[ "$mask" =~ ^([0-9]|[12][0-9]|3[0-2])$ ]] || { echo "Invalid subnet prefix." >&2; exit 2; }
    dns="${6:-$gateway}"
    [[ -n "${7:-}" ]] && dns+=",$7"
    nmcli connection modify "$connection" ipv4.method manual ipv4.addresses "$address/$mask" ipv4.gateway "$gateway" ipv4.dns "$dns"
    ;;
  *)
    echo "Mode must be dhcp or static." >&2
    exit 2
    ;;
esac

nmcli connection up "$connection" >/dev/null
echo "Applied $mode configuration to $iface using NetworkManager connection $connection."
