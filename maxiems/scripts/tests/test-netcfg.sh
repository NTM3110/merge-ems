#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
helper="$script_dir/../netcfg.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/bin" "$tmp/sys/eth0" "$tmp/state"

cat >"$tmp/bin/nmcli" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf '%q ' "$@" >>"$MOCK_LOG"
printf '\n' >>"$MOCK_LOG"

if [[ "$*" == *"-f NAME,UUID connection show" ]]; then
  case "$MOCK_SCENARIO" in
    absent)
      [[ -f "$MOCK_STATE/added" ]] && printf 'bms-eth0:uuid-new\n'
      ;;
    existing|wrong-interface|wrong-type)
      printf 'bms-eth0:uuid-managed\nuser-profile:uuid-user\n'
      ;;
    duplicate)
      printf 'bms-eth0:uuid-one\nbms-eth0:uuid-two\n'
      ;;
  esac
  exit 0
fi
if [[ "$*" == "connection add type ethernet ifname eth0 con-name bms-eth0" ]]; then
  touch "$MOCK_STATE/added"
  exit 0
fi
if [[ "$*" == "-g connection.type,connection.interface-name connection show uuid "* ]]; then
  case "$MOCK_SCENARIO" in
    wrong-interface) printf '802-3-ethernet\neth1\n' ;;
    wrong-type) printf 'wifi\neth0\n' ;;
    *) printf '802-3-ethernet\neth0\n' ;;
  esac
  exit 0
fi
exit 0
EOF
chmod +x "$tmp/bin/nmcli"

run_helper() {
  local scenario=$1
  shift
  : >"$tmp/log"
  MOCK_SCENARIO="$scenario" MOCK_LOG="$tmp/log" MOCK_STATE="$tmp/state" \
    MAXIEMS_NETCFG_TESTING=1 MAXIEMS_NETCFG_SYS_CLASS_NET="$tmp/sys" \
    PATH="$tmp/bin:$PATH" bash "$helper" eth0 "$@"
}

assert_command() {
  grep -Fqx -- "$1" "$tmp/log" || {
    echo "Missing exact nmcli command: $1" >&2
    exit 1
  }
}

assert_no_command() {
  if grep -Fqx -- "$1" "$tmp/log"; then
    echo "Unexpected nmcli command: $1" >&2
    exit 1
  fi
}

rm -f "$tmp/state/added"
run_helper absent dhcp
assert_command 'connection add type ethernet ifname eth0 con-name bms-eth0 '
assert_command "connection modify uuid uuid-new ipv4.method auto ipv4.addresses '' ipv4.gateway '' ipv4.dns '' ipv4.routes '' "
assert_command 'connection up uuid uuid-new '

run_helper existing static 192.168.10.2 24 192.168.10.1 1.1.1.1
assert_no_command 'connection add type ethernet ifname eth0 con-name bms-eth0 '
assert_command 'connection modify uuid uuid-managed ipv4.method manual ipv4.addresses 192.168.10.2/24 ipv4.gateway 192.168.10.1 ipv4.dns 1.1.1.1 '
assert_command 'connection up uuid uuid-managed '

run_helper existing static 192.168.10.2 255.255.255.0 192.168.10.1
assert_command 'connection modify uuid uuid-managed ipv4.method manual ipv4.addresses 192.168.10.2/24 ipv4.gateway 192.168.10.1 ipv4.dns 192.168.10.1 '

run_helper existing static 192.168.10.2 255.255.255.0 ''
assert_command "connection modify uuid uuid-managed ipv4.method manual ipv4.addresses 192.168.10.2/24 ipv4.gateway '' ipv4.dns '' "

run_helper existing static 192.168.10.2 24 '' 1.1.1.1 8.8.8.8
assert_command "connection modify uuid uuid-managed ipv4.method manual ipv4.addresses 192.168.10.2/24 ipv4.gateway '' ipv4.dns 1.1.1.1\,8.8.8.8 "

if run_helper wrong-interface dhcp >"$tmp/error" 2>&1; then
  echo 'Wrong-interface managed profile was accepted.' >&2
  exit 1
fi
grep -q 'bound to eth1, not eth0' "$tmp/error"
! grep -q 'connection modify' "$tmp/log"

if run_helper wrong-type dhcp >"$tmp/error" 2>&1; then
  echo 'Wrong-type managed profile was accepted.' >&2
  exit 1
fi
grep -q 'is not an Ethernet profile' "$tmp/error"
! grep -q 'connection modify' "$tmp/log"

if run_helper duplicate dhcp >"$tmp/error" 2>&1; then
  echo 'Duplicate managed profiles were accepted.' >&2
  exit 1
fi
grep -q 'Managed connection name is ambiguous' "$tmp/error"
! grep -q 'connection modify' "$tmp/log"

rm -f "$tmp/state/added"
if run_helper absent static 192.168.10.2 255.0.255.0 192.168.10.1 >"$tmp/error" 2>&1; then
  echo 'Non-contiguous subnet mask was accepted.' >&2
  exit 1
fi
grep -q 'Subnet mask must be contiguous' "$tmp/error"
[[ ! -e "$tmp/state/added" ]] || { echo 'Invalid request created a managed profile.' >&2; exit 1; }
[[ ! -s "$tmp/log" ]] || { echo 'Invalid request invoked nmcli.' >&2; exit 1; }

echo 'netcfg helper tests passed'
