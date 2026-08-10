# MaxiEMS Wi-Fi Setup

This guide enables the Maintenance -> WiFi page to scan and connect through
NetworkManager. Run the commands on the MaxiEMS host.

## 1. Install and start NetworkManager

```bash
sudo apt update
sudo apt install -y network-manager
sudo systemctl enable --now NetworkManager
nmcli device status
```

Confirm that a Wi-Fi device is listed, normally `wlan0`.

```bash
nmcli device wifi list
```

## 2. Install the MaxiEMS helper

Run this from the repository root:

```bash
sudo install -o root -g openems -m 0750 \
  maxiems/scripts/maxiems-wifi \
  /usr/local/sbin/maxiems-wifi
```

The helper supports these commands:

```bash
sudo /usr/local/sbin/maxiems-wifi status
sudo /usr/local/sbin/maxiems-wifi scan
```

## 3. Allow the Edge service user to run the helper

Find the user that runs the OpenEMS Edge service:

```bash
systemctl show -p User openems-edge
```

If that command returns an empty value, the service runs as root and no sudoers
entry is needed. Otherwise, replace `openems` below with the returned user.

```bash
sudo visudo -f /etc/sudoers.d/maxiems-wifi
```

Add exactly this line:

```sudoers
openems ALL=(root) NOPASSWD: /usr/local/sbin/maxiems-wifi status, /usr/local/sbin/maxiems-wifi scan, /usr/local/sbin/maxiems-wifi connect *
```

Validate that the Edge user can invoke the helper without a password prompt:

```bash
sudo -u openems sudo -n /usr/local/sbin/maxiems-wifi status
sudo -u openems sudo -n /usr/local/sbin/maxiems-wifi scan
printf '%s\n' 'YOUR_WIFI_PASSWORD' | \
  sudo -u openems sudo -n /usr/local/sbin/maxiems-wifi connect \
  'YOUR_SSID' 'AA:BB:CC:DD:EE:FF'
```

## 4. Test a connection

Use a BSSID from the scan output. The password is supplied through standard
input so it is not included in the command line.

```bash
printf '%s\n' 'YOUR_WIFI_PASSWORD' | \
  sudo /usr/local/sbin/maxiems-wifi connect 'YOUR_SSID' 'AA:BB:CC:DD:EE:FF'
```

Verify the connection:

```bash
nmcli device status
nmcli connection show --active
sudo /usr/local/sbin/maxiems-wifi status
```

After this succeeds, open Maintenance -> WiFi, scan networks, and use Connect.
NetworkManager saves the connection profile, so it reconnects after a reboot.

## Troubleshooting

- `nmcli: command not found`: install and start NetworkManager in step 1.
- No Wi-Fi interface: check the adapter, driver, firmware, and `rfkill list`.
- `sudo: a password is required`: correct the service user and sudoers entry in
  step 3.
- Scan works but connection fails: verify the SSID, BSSID, password, and access
  point signal with `nmcli device wifi list`.
- The Maintenance page cannot load Wi-Fi status: confirm Edge can reach
  `/usr/local/sbin/maxiems-wifi` with `sudo -n` as its service user.

## Security Note

Keep the password on standard input as shown above; never add it to the command
arguments or logs. Keep the sudoers entries limited to the helper's three
supported actions rather than allowing the helper path without arguments.
