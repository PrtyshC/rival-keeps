# Deploying the game server

The server runs on one small Oracle Cloud VM. Players get a Windows folder that already contains Java, so they install nothing. Replace `your-name.duckdns.org` and `VM_IP` with your own values throughout.

## 1. Oracle Cloud VM

1. Sign up at oracle.com/cloud/free. It asks for a card to verify identity. Choose a home region close to your playtesters. You can't change it later.
2. Create an instance: **Compute, Instances, Create**.
   - Image: **Canonical Ubuntu 24.04**.
   - Shape: **VM.Standard.E2.1.Micro** (Always Free, 1 GB RAM).
   - Networking: first run **Networking, Virtual cloud networks, Start VCN Wizard, Create VCN with Internet Connectivity**. Then select that network and its **public** subnet here, and turn on **Assign a public IPv4 address**.
   - SSH keys: let Oracle generate a key pair and save the private key.
3. Reserve the public IP so it doesn't change: **Networking, IP Management, Reserved Public IPs**. Create one and attach it to the instance.
4. Open port 5555 in the cloud firewall: **Networking, Virtual Cloud Networks**, your VCN, **Security Lists**, the default list. Add an ingress rule with source `0.0.0.0/0`, protocol TCP, destination port `5555`.
5. Open port 5555 on the server too. Ubuntu images on Oracle have a local firewall that blocks everything except SSH. Connect and run:
   ```
   ssh -i key.pem ubuntu@VM_IP
   sudo iptables -I INPUT 1 -p tcp --dport 5555 -j ACCEPT   # position 1 puts it above Oracle's REJECT rule
   sudo DEBIAN_FRONTEND=noninteractive apt install -y iptables-persistent
   sudo netfilter-persistent save
   ```

## 2. Server software

```
sudo apt update && sudo apt install -y openjdk-21-jre-headless sqlite3
# A small swap file stops the 1 GB machine running out of memory.
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

sudo useradd --system --home /opt/rivalkeeps --shell /usr/sbin/nologin rivalkeeps
sudo mkdir -p /opt/rivalkeeps/data /opt/rivalkeeps/logs /opt/rivalkeeps/backups
sudo chown -R rivalkeeps:rivalkeeps /opt/rivalkeeps
```

From your PC (PowerShell, in the project folder, after `mvn clean package`):

```
scp -i key.pem target\rival-keeps-1.0-all.jar deploy\backup.sh deploy\rivalkeeps.service ubuntu@VM_IP:/tmp/
```

If `ssh` or `scp` refuses the key with "UNPROTECTED PRIVATE KEY FILE", lock the key to your Windows user, then retry:

```
icacls key.pem /inheritance:r /grant:r "$($env:USERNAME):R"
```

On the VM:

```
sudo mv /tmp/rival-keeps-1.0-all.jar /tmp/backup.sh /opt/rivalkeeps/
sudo chmod +x /opt/rivalkeeps/backup.sh
sudo chown rivalkeeps:rivalkeeps /opt/rivalkeeps/*.jar /opt/rivalkeeps/backup.sh
sudo mv /tmp/rivalkeeps.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now rivalkeeps
sudo systemctl status rivalkeeps          # should say "active (running)"
journalctl -u rivalkeeps -n 20            # should say "started on port 5555"
```

The service restarts on crash and on reboot. The database is created in `/opt/rivalkeeps/data` on first start.

Nightly backup:

```
sudo crontab -u rivalkeeps -e
# add this line:
15 4 * * * /opt/rivalkeeps/backup.sh
```

Test it once, from a folder the service user can read:

```
sudo -u rivalkeeps sh -c 'cd /opt/rivalkeeps && ./backup.sh'
```

## 3. DuckDNS name

1. Go to duckdns.org and sign in with an account (Google or GitHub, for example).
2. Create a subdomain, such as `your-name`. It becomes `your-name.duckdns.org`.
3. Set its IP to `VM_IP` and save. Because the public IP is reserved, this only needs doing once.

## 4. Test the server from outside

Use your phone's hotspot, not your home Wi-Fi, so the test goes through the internet:

```
Test-NetConnection your-name.duckdns.org -Port 5555
```

`TcpTestSucceeded : True` means players can reach the server.

## 5. Build the player download

```
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot"
mvn clean package
deploy\build-client-bundle.bat your-name.duckdns.org
```

Maven on this PC defaults to Java 8, so set `JAVA_HOME` to your Temurin 21 folder first. The bundle script finds Temurin 21 on its own if `JAVA_HOME` is wrong.

This writes `build\client-bundle\RivalKeeps-Windows.zip`, about 85 MB. It contains Java and the art, and it connects to your server with no setup. Share it through Google Drive. Discord's upload limit is too small for it. The zip already includes `PLAYERS.txt`, a short guide for testers.

Check it once on your phone hotspot: unzip, double-click `RivalKeeps.exe`, and log in.

## 6. Keep an eye on it

- Create a free UptimeRobot monitor: type **Port**, host `your-name.duckdns.org`, port `5555`, every 5 minutes. It emails you when the server is down.
- Oracle may stop Always Free instances that stay idle for a long time. Check the instance is still running now and then. Oracle's rule has changed over time, so read the current **Idle Compute Instances** section at docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm. Upgrading the account to Pay As You Go is the usual way to avoid this, but check Oracle's current terms first.
- Read the logs with `journalctl -u rivalkeeps -f`, or open the files in `/opt/rivalkeeps/logs`.
- Copy a backup off the VM now and then, for example `scp -i key.pem ubuntu@VM_IP:/opt/rivalkeeps/backups/*.db .`.

## 7. Updating the server

Deploys restart the server, which logs everyone out and ends running matches. Warn testers first and deploy between sessions.

```
mvn clean package
scp -i key.pem target\rival-keeps-1.0-all.jar ubuntu@VM_IP:/tmp/
# on the VM:
sudo -u rivalkeeps sh -c 'cd /opt/rivalkeeps && ./backup.sh' &&
sudo cp -p /opt/rivalkeeps/rival-keeps-1.0-all.jar /opt/rivalkeeps/previous.jar &&
sudo mv /tmp/rival-keeps-1.0-all.jar /opt/rivalkeeps/ &&
sudo chown rivalkeeps:rivalkeeps /opt/rivalkeeps/rival-keeps-1.0-all.jar &&
sudo systemctl restart rivalkeeps
```

To roll back the jar (this does not undo database changes):

```
sudo cp -p /opt/rivalkeeps/previous.jar /opt/rivalkeeps/rival-keeps-1.0-all.jar
sudo systemctl restart rivalkeeps
```

If a change alters the network protocol, testers with the old download can't connect. Send them a new zip.

## 8. Website and Mac downloads

`https://rivalkeeps.duckdns.org` is served by Caddy from `/srv/rivalkeeps` on the same VM. Ports 80 and 443 are open in the Oracle security list and in iptables, added like 5555. Caddy gets and renews the HTTPS certificate itself.

Mac downloads: get Temurin 21 JRE `.tar.gz` files for macOS (aarch64 and x64) from adoptium.net, check their SHA-256, then run this once for each, from the project folder:

```
python -I deploy/build-mac-bundle.py jre.tar.gz build/mac-bundle/RivalKeeps-Mac-AppleSilicon.tar.gz . target/rival-keeps-1.0-all.jar
```

The Intel one is named `RivalKeeps-Mac-Intel.tar.gz`. Neither has been tried on a real Mac yet. `play.sh` clears the macOS quarantine flag (`xattr -dr com.apple.quarantine`) and stops with a message if an Apple Silicon bundle is run on an Intel Mac. Check a bundle's chip with `tar -xzOf bundle.tar.gz RivalKeeps/runtime/Contents/Home/bin/java | head -c 8 | od -An -tx1`: `cf fa ed fe 0c 00 00 01` is arm64, `... 07 00 00 01` is x86_64.

First setup on the VM, with `deploy/Caddyfile` copied to `/tmp`:

```
sudo apt install -y caddy
sudo iptables -I INPUT 1 -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 1 -p tcp --dport 443 -j ACCEPT
sudo netfilter-persistent save
sudo mkdir -p /srv/rivalkeeps /etc/systemd/system/caddy.service.d
# Low priority and a memory cap, so downloads never starve the game.
printf '[Service]
Nice=10
CPUWeight=20
MemoryMax=250M
' | sudo tee /etc/systemd/system/caddy.service.d/rivalkeeps.conf
sudo install -m 644 /tmp/Caddyfile /etc/caddy/Caddyfile
sudo systemctl daemon-reload && sudo systemctl restart caddy
```

To update the site, copy `deploy/site` and a `downloads` folder with the three files into `/srv/rivalkeeps`. The game server does not need a restart.

## 9. When the project is finished

Terminate the instance and release the reserved IP. Otherwise they keep running and may be reclaimed or charged later. Delete the DuckDNS subdomain if you no longer need it.

## Security notes

- Passwords travel over plain TCP. Give testers throwaway passwords.
- Only ports 5555, 80, 443 and SSH are open. Keep the SSH key private.
- The VM is a playtest server, not a production service. Don't reuse real passwords.
