#!/bin/bash
set -Eeuo pipefail
umask 077
export DEBIAN_FRONTEND=noninteractive LC_ALL=C.UTF-8
box=/opt/tiezhu
cd /root
say() { printf '%s\n' "$1" > "$box/phase"; }
save() { step=$1; printf '%s\n' "$step" > "$box/state"; }
cancel() { if [[ -e "$box/stop" ]]; then exit 0; fi; }
mirror_args=()
apt() { apt-get "${mirror_args[@]}" -o Acquire::Retries=1 -o Acquire::https::Timeout=18 -o Acquire::http::Timeout=18 -o Acquire::Languages=none -o Dpkg::Use-Pty=0 -o Dpkg::Options::=--force-confold -o APT::Update::Error-Mode=any -y "$@"; }
fetch_packages() {
    local log="$box/fetch.log"
    if apt install --download-only --no-install-recommends "$@" 2>&1 | tee "$log"; then
        rm -f "$log"
        return 0
    fi
    if grep -Eqi 'dpkg was interrupted|dpkg --configure -a' "$log"; then
        # Only repair interrupted packages inside this app's own Ubuntu.
        rm -f "$log"
        say ubuntu-repair
        dpkg --force-confold --configure -a || { say ubuntu-interrupted; exit 1; }
        apt install --download-only --no-install-recommends "$@" || return 1
        return 0
    fi
    if grep -Eqi 'No space left on device|not enough free space|ENOSPC' "$log"; then
        say ubuntu-space
        exit 1
    fi
    if grep -Eqi 'Could not get lock|Unable to acquire .*lock' "$log"; then
        say ubuntu-lock
        exit 1
    fi
    rm -f "$log"
    return 1
}
install_packages() {
    local stage=$1 log="$box/install.log" rc
    shift
    # With a local .deb, Ubuntu APT's --no-download can lose its absolute
    # pathname. Let APT reuse the downloaded dependencies normally instead.
    local -a options=()
    if [[ $stage == libs ]]; then options+=(--no-download); fi
    say "$stage-install"
    if apt install "${options[@]}" --no-install-recommends "$@" 2>&1 | tee "$log"; then
        rm -f "$log"
        return 0
    else
        rc=$?
    fi
    if grep -Eqi 'No space left on device|not enough free space|ENOSPC' "$log"; then
        say ubuntu-space
    elif grep -Eqi 'Could not get lock|Unable to acquire .*lock' "$log"; then
        say ubuntu-lock
    elif grep -Eqi 'dpkg was interrupted|dpkg --configure -a' "$log"; then
        say ubuntu-interrupted
    fi
    rm -f "$log"
    return "$rc"
}
ubuntu_packages() {
    local stage=$1
    shift
    local repo="$box/ubuntu-tuna.list" route host suite previous
    local -a routes=(tuna ustc)
    previous=$(cat "$box/apt-route" 2>/dev/null || :)
    if [[ $stage == qq && $previous == ustc ]]; then routes=(ustc tuna); fi
    for route in "${routes[@]}"; do
        cancel
        if [[ $route == tuna ]]; then host=mirrors.tuna.tsinghua.edu.cn; else host=mirrors.ustc.edu.cn; fi
        for suite in noble noble-updates noble-security; do
            printf 'deb https://%s/ubuntu-ports %s main universe restricted multiverse\n' "$host" "$suite"
        done > "$repo"
        mirror_args=(-o "Dir::Etc::sourcelist=$repo" -o Dir::Etc::sourceparts=- -o APT::Get::List-Cleanup=false)
        if [[ -r "$box/tls-ca.pem" ]]; then
            mirror_args+=(-o "Acquire::https::CAInfo=$box/tls-ca.pem")
        fi
        say "$stage-$route"
        if { [[ $stage == qq && $route == "$previous" ]] || apt update; } && fetch_packages "$@"; then
            cancel
            install_packages "$stage" "$@" || return $?
            printf '%s\n' "$route" > "$box/apt-route"
            return 0
        fi
        mirror_args=()
    done
    cancel
    say "$stage-original"
    apt update
    fetch_packages "$@"
    cancel
    install_packages "$stage" "$@" || return $?
    printf '%s\n' original > "$box/apt-route"
}
get() { wget -q --https-only --timeout=35 --tries=3 -O "$1" "$2"; }
step=$(cat "$box/state")
pkg=NeroNet-2.3.3-linux-arm64-with-node
if [[ $step == ubuntu ]]; then
    say libs
    ubuntu_packages libs ca-certificates wget libasound2t64 xvfb fonts-wqy-microhei xdotool imagemagick zbar-tools qrencode xauth x11-utils libnss3 libgbm1 libgtk-3-0t64 libxss1 libxtst6 libdrm2 libnotify4 libsecret-1-0 procps dbus-x11
    save libs
fi
cancel
if [[ $step == libs ]]; then
    say qq-download
    wget -nv --https-only --timeout=35 --tries=3 --continue -O /root/linuxqq.deb 'https://qqdl.gtimg.cn/qqfile/QQNT/9.9.38/beta/94678ac2/linuxqq_3.2.36-55173_arm64.deb'
    cancel
    chmod 644 linuxqq.deb
    ubuntu_packages qq /root/linuxqq.deb
    save qq
    rm -f linuxqq.deb "$box/apt-route" "$box/ubuntu-tuna.list" "$box/tls-ca.pem"
    apt clean || :
fi
cancel
if [[ $step == qq ]]; then
    say nero
    get nero.tar.gz "https://github.com/RinkaSK/NeroNet/releases/download/v2.3.3/$pkg.tar.gz" ||
        wget -q --https-only --timeout=35 --tries=2 --header='Accept: application/octet-stream' -O nero.tar.gz 'https://api.github.com/repos/RinkaSK/NeroNet/releases/assets/919287006'
    cancel
    tar -xzf nero.tar.gz
    save ready
    rm -f nero.tar.gz
fi
cancel
say config
cd "/root/$pkg"
mkdir -p data/config
./node <<'TIEZHU_CONFIG'
@@CONFIG@@
TIEZHU_CONFIG
rm -f "$box/login.key" data/login-qr.png
say start
unset DISPLAY
if [[ ${1:-0} == 1 ]]; then
    say x11
    export DISPLAY=:17
    xwininfo -root >/dev/null
    say start
fi
finish() {
    local rc=$?
    trap - EXIT
    rm -f "$box/qr" "$box/qr.new" data/login-qr.png data/login-window.png
    ./stop.sh >/dev/null 2>&1 || :
    exit "$rc"
}
if [[ ${1:-0} == 1 ]]; then
    ./start.sh &
    launcher=$!
    trap finish EXIT
    # Leave the native QQ UI alone. Only move its login window above the keyboard.
    for i in {1..90}; do
        cancel
        if [[ -n $launcher ]] && ! kill -0 "$launcher" 2>/dev/null; then
            wait "$launcher"
            launcher=
        fi
        id=$(xdotool search --onlyvisible --class qq 2>/dev/null | head -1 || :)
        if [[ -n $id ]]; then
            if xdotool getwindowgeometry "$id" | grep -q 'Geometry: 320x460'; then
                width=$(xdotool getdisplaygeometry | cut -d' ' -f1)
                xdotool windowmove "$id" "$(( (width-320)/2 ))" 52 windowfocus "$id" || :
            fi
            break
        fi
        sleep 1
    done
    [[ -n $id ]] || exit 1
    say window
    SECONDS=0
    until [[ -e "$box/connected" ]]; do
        cancel
        (( SECONDS < 900 )) || exit 1
        xwininfo -root >/dev/null
        sleep 3
    done
    say online
    while [[ ! -e "$box/stop" ]]; do sleep 3; done
    exit 0
fi
./start.sh
trap finish EXIT
cancel
say login
# NeroNet's official CLI creates and refreshes its own login-qr.png.
./login-qr.sh --timeout 600 >/dev/null 2>&1 &
helper=$!
while kill -0 "$helper" 2>/dev/null; do
    cancel
    if base64 -w 0 2>/dev/null < data/login-qr.png > "$box/qr.new"; then
        mv "$box/qr.new" "$box/qr"
    fi
    sleep 3
done
wait "$helper"
rm -f "$box/qr" "$box/qr.new"
say online
while [[ ! -e "$box/stop" ]]; do sleep 3; done
