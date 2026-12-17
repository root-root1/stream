#!/usr/bin/env bash
#
# Run on your own machine. Makes the services on AWS EC2 appear on localhost.
#
#   ./tunnel.sh up        open the tunnel
#   ./tunnel.sh status    is it open?
#   ./tunnel.sh down      close it
#   ./tunnel.sh cert      download the Elasticsearch CA certificate
#
# Needs a .env file in the same folder as this script:
#   TUNNEL_HOST=your-ec2-ip-or-dns
#   TUNNEL_USER=ubuntu
#   TUNNEL_KEY=~/.ssh/aws.pem

set -euo pipefail

die() { echo "error: $*" >&2; exit 1; }

dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
[ -f "$dir/.env" ] || die "create $dir/.env first (see the top of this script)"
source "$dir/.env"

[ -n "${TUNNEL_HOST:-}" ] || die "TUNNEL_HOST is not set in $dir/.env"
target="${TUNNEL_USER:-ubuntu}@$TUNNEL_HOST"
key="${TUNNEL_KEY:-$HOME/.ssh/id_ed25519}"
key="${key/#\~/$HOME}"
[ -f "$key" ] || die "ssh key not found: $key"

sock="$HOME/.ssh/linkedin-tunnel.sock"     # lets 'status' and 'down' find the tunnel
ssh_opts=(-i "$key" -o IdentitiesOnly=yes -o StrictHostKeyChecking=accept-new)

is_up() { ssh -S "$sock" -O check "$target" 2>/dev/null; }

case "${1:-up}" in
  up)
    if is_up; then echo "tunnel already up"; exit 0; fi
    mkdir -p "$HOME/.ssh"
    rm -f "$sock"
    ssh "${ssh_opts[@]}" -f -N -M -S "$sock" \
      -o ExitOnForwardFailure=yes -o ServerAliveInterval=30 \
      -L 5432:localhost:5432 \
      -L 6379:localhost:6379 \
      -L 9092:localhost:9092 \
      -L 9200:localhost:9200 \
      "$target" || die "tunnel failed. Read the ssh message printed before this line."
    echo "tunnel up:"
    echo "  postgres       localhost:5432"
    echo "  redis          localhost:6379"
    echo "  kafka          localhost:9092"
    echo "  elasticsearch  https://localhost:9200"
    ;;
  down)
    if is_up; then ssh -S "$sock" -O exit "$target" 2>/dev/null; echo "tunnel closed"
    else echo "no tunnel running"; fi
    ;;
  status)
    if is_up; then echo "tunnel up"; else echo "tunnel down"; fi
    ;;
  cert)
    ssh "${ssh_opts[@]}" "$target" \
      'docker exec elasticsearch cat config/certs/ca/ca.crt' > "$dir/ca.crt.tmp" \
      || { rm -f "$dir/ca.crt.tmp"; die "could not read the certificate. Is elasticsearch running on EC2?"; }
    mv "$dir/ca.crt.tmp" "$dir/ca.crt"
    echo "saved $dir/ca.crt"
    ;;
  *) die "usage: ./tunnel.sh up|down|status|cert" ;;
esac