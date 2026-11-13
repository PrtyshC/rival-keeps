# Deploying the game server

The server runs on one small Oracle Cloud VM. Players get a Windows folder that already contains Java, so they install nothing. Replace `your-name.duckdns.org` and `VM_IP` with your own values throughout.

## 1. Oracle Cloud VM

1. Sign up at oracle.com/cloud/free. It asks for a card to verify identity. Choose a home region close to your playtesters. You can't change it later.
2. Create an instance: **Compute, Instances, Create**.
   - Image: **Canonical Ubuntu 24.04**.
   - Shape: **VM.Standard.E2.1.Micro** (Always Free, 1 GB RAM).
   - Networking: assign a public IPv4 address.
   - SSH keys: let Oracle generate a key pair and save the private key.
3. Reserve the public IP so it doesn't change: **Networking, IP Management, Reserved Public IPs**. Create one and attach it to the instance.
4. Open port 5555 in the cloud firewall: **Networking, Virtual Cloud Networks**, your VCN, **Security Lists**, the default list. Add an ingress rule with source `0.0.0.0/0`, protocol TCP, destination port `5555`.
5. Open port 5555 on the server too. Ubuntu images on Oracle have a local firewall that blocks everything except SSH. Connect and run:
   ```
   ssh -i key.pem ubuntu@VM_IP
   sudo iptables -L INPUT --line-numbers      # find the REJECT line
   sudo iptables -I INPUT 6 -p tcp --dport 5555 -j ACCEPT   # use the number before the REJECT line
   sudo apt install -y iptables-persistent && sudo netfilter-persistent save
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
mvn clean package
deploy\build-client-bundle.bat your-name.duckdns.org
```

This writes `build\client-bundle\RivalKeeps-Windows.zip`. It contains Java and the art, and it connects to your server with no setup. Share the zip with testers through Google Drive or Discord. The zip already includes `PLAYERS.txt`, a short guide for testers.

Check it once on your phone hotspot: unzip, double-click `RivalKeeps.exe`, and log in.

## 6. Keep an eye on it

- Create a free UptimeRobot monitor: type **Port**, host `your-name.duckdns.org`, port `5555`, every 5 minutes. It emails you when the server is down.
- Read the logs with `journalctl -u rivalkeeps -f`, or open the files in `/opt/rivalkeeps/logs`.
- Copy a backup off the VM now and then, for example `scp -i key.pem ubuntu@VM_IP:/opt/rivalkeeps/backups/*.db .`.

## 7. Updating the server

Deploys restart the server, which logs everyone out and ends running matches. Warn testers first and deploy between sessions.

```
mvn clean package
scp -i key.pem target\rival-keeps-1.0-all.jar ubuntu@VM_IP:/tmp/
# on the VM:
sudo mv /tmp/rival-keeps-1.0-all.jar /opt/rivalkeeps/ && sudo chown rivalkeeps:rivalkeeps /opt/rivalkeeps/rival-keeps-1.0-all.jar
sudo systemctl restart rivalkeeps
```

If a change alters the network protocol, testers with the old download can't connect. Send them a new zip.

## 8. When the project is finished

Terminate the instance and release the reserved IP. Otherwise they keep running and may be reclaimed or charged later. Delete the DuckDNS subdomain if you no longer need it.

## Security notes

- Passwords travel over plain TCP. Give testers throwaway passwords.
- Only port 5555 and SSH are open. Keep the SSH key private.
- The VM is a playtest server, not a production service. Don't reuse real passwords.
