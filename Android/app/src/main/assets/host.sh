#!/data/data/com.termux/files/usr/bin/bash
# Executed by Termux RUN_COMMAND with the settings supplied on stdin.
set -Eeuo pipefail
umask 077
export DEBIAN_FRONTEND=noninteractive
box="$HOME/.local/share/$instance"
mkdir -p "$box"
cd "$box"
say() { printf '%s\n' "$1" > phase; }
running() { read -r pid < pid 2>/dev/null && [[ $pid =~ ^[0-9]+$ ]] && kill -0 "$pid" 2>/dev/null; }
if running 2>/dev/null; then printf '%s\n' busy; exit 0; fi
printf '%s\n' "$$" > pid
rm -f stop qr qr.new connected
say termux
xpid=
apt_work=
old_x=()
@@MIRROR@@
cleanup() {
    rc=$?
    trap - EXIT
    drop_lists
    if [[ -n $xpid ]]; then
        if ((${#old_x[@]})); then
            termux-x11-preference "${old_x[@]}" >/dev/null 2>&1 || :
        fi
        kill "$xpid" 2>/dev/null || :
        wait "$xpid" 2>/dev/null || :
    fi
    if [[ -e stop || $rc == 0 ]]; then
        say stopped
    else
        say "failed-$(cat phase)"
    fi
    rm -f login.key qr qr.new connected pid tls-ca.pem
    cat phase
    exit "$rc"
}
trap cleanup EXIT
cancel() { if [[ -e stop ]]; then exit 0; fi; }
fetch() {
    curl --proto '=https' --proto-redir '=https' -fsSL --connect-timeout 12 --speed-time 25 --speed-limit 500 --max-time 300 -o ubuntu.tar.gz "$1"
}
open_display() {
    say x11
    if ! command -v termux-x11 >/dev/null; then
        termux_packages x11 termux-x11-nightly
        say x11
    fi
    cancel
    if pgrep -f '^termux-x11 com[.]termux[.]x11 :' >/dev/null 2>&1; then
        say xbusy
        return 1
    fi
    termux-x11 :17 -nolisten tcp &
    xpid=$!
    for i in {1..24}; do
        cancel
        kill -0 "$xpid" 2>/dev/null || return 1
        if [[ -S "$TMPDIR/.X11-unix/X17" ]]; then break; fi
        sleep 0.5
    done
    [[ -S "$TMPDIR/.X11-unix/X17" ]] || return 1
    # Temporarily enlarge the login window. Restore the user's settings at exit.
    local prefs mode size touch
    prefs=$(termux-x11-preference list 2>/dev/null || :)
    mode=$(sed -n 's/^"displayResolutionMode"="\([^"]*\)"$/\1/p' <<<"$prefs")
    size=$(sed -n 's/^"displayResolutionCustom"="\([0-9]*x[0-9]*\)"$/\1/p' <<<"$prefs")
    touch=$(sed -n 's/^"touchMode"="\([^"]*\)"$/\1/p' <<<"$prefs")
    if [[ -n $mode && -n $size && -n $touch ]]; then
        old_x=("displayResolutionMode:$mode" "displayResolutionCustom:$size" "touchMode:$touch")
        termux-x11-preference touchMode:"Simulated touchscreen" displayResolutionMode:custom displayResolutionCustom:520x980 >/dev/null 2>&1 || :
    fi
}
start_tiezhu() {
    step=$(cat state 2>/dev/null || :)
    if [[ -z $step ]]; then
        if ! command -v curl >/dev/null || ! command -v proot-distro >/dev/null || ! proot-distro install --help 2>&1 | grep -- '--name' >/dev/null; then
            termux_packages proot proot-distro curl
        fi
        cancel
        say ubuntu
        if ! proot-distro login --isolated "$instance" -- /bin/true >/dev/null 2>&1; then
            base_image
            cancel
            proot-distro install ./ubuntu.tar.gz --name "$instance" --architecture aarch64
        fi
        printf 'ubuntu\n' > state
        rm -f ubuntu.tar.gz
    fi
    cancel
    say boot
    local binds=()
    if [[ $step == qq ]]; then
        # Only bind the exact file the user chose to save into Termux on retry.
        local shared="$HOME/downloads/@@NERO_NAME@@.tar.gz"
        if [[ -f "$shared" && ! -L "$shared" ]]; then
            binds+=(--bind "$shared:/opt/tiezhu-nero-import.tar.gz")
        fi
    fi
    if [[ $window == 1 ]]; then
        open_display
        binds+=(--bind "$TMPDIR/.X11-unix:/tmp/.X11-unix")
    fi
    if [[ $step != ready ]]; then
        # A fresh Ubuntu Base may not have its own HTTPS root certificates yet.
        cp "$PREFIX/etc/tls/cert.pem" "$box/tls-ca.pem" 2>/dev/null || :
    fi
    printf '%s\n%s\n%s\n' "$account" "$port" "$secret" > login.key
    unset secret
    cat > guest.sh <<'TIEZHU_GUEST'
@@GUEST@@
TIEZHU_GUEST
    proot-distro login --isolated "${binds[@]}" --bind "$box:/opt/tiezhu" "$instance" -- /bin/bash /opt/tiezhu/guest.sh "$window"
}
start_tiezhu > session.log 2>&1 < /dev/null
