#!/usr/bin/env bash
# Offline regression tests for the Ubuntu installation path. No root required.
set -Eeuo pipefail
umask 077
box=$(mktemp -d "${TMPDIR:-/tmp}/tzubuntu.XXXXXXXX")
trap 'rm -f "$box"/{install.log,fetch.log,apt-route,ubuntu-tuna.list}; rmdir "$box"' EXIT
cancel() { :; }
say() { echo "stage $1"; }
source <(sed -n '/^mirror_args=()/,/^# End of Ubuntu package helpers/p' "$(dirname "$0")/../app/src/main/assets/guest.sh")

apt() {
    local args=" $* "
    if [[ $1 == update ]]; then
        if [[ $scenario == switch && $route == tuna ]]; then return 100; fi
        return 0
    fi
    if [[ $args == *" --download-only "* ]]; then
        case "$scenario" in
            switch) if [[ $route == tuna ]]; then return 100; fi ;;
            recover) if [[ $repaired == no ]]; then echo 'dpkg was interrupted'; return 100; fi ;;
            blocked) echo 'Could not get lock /var/lib/dpkg/lock'; return 100 ;;
        esac
        return 0
    fi
    if [[ $args == *'.deb '* ]]; then
        # Ubuntu 24.04 APT can lose the local archive path in offline mode.
        if [[ $args == *' --no-download '* || $args != *' /root/linuxqq.deb '* ]]; then
            echo "E: Internal Error, Pathname to install is not absolute"; return 100
        fi
        if [[ $scenario == space ]]; then echo 'No space left on device'; return 1; fi
        echo "installed QQ via $route"
    elif [[ $args == *' --no-download '* ]]; then
        echo 'installed cached packages'
    else
        return 1
    fi
}
dpkg() { repaired=yes; echo repaired; }
run_ubuntu_case() {
    local scenario=$1 pattern=$2 repaired=no trace rc=0
    printf 'tuna\n' > "$box/apt-route"
    trace=$(
        if [[ $scenario == libs ]]; then
            ubuntu_packages libs example || exit 1
        else
            ubuntu_packages qq /root/linuxqq.deb || exit 1
        fi
    ) || rc=$?
    if [[ "$trace/$rc" != *"$pattern" ]]; then
        printf 'FAIL %s\n%s/%s\n' "$scenario" "$trace" "$rc" >&2; exit 1
    fi
    echo "OK Ubuntu $scenario"
}
run_ubuntu_case libs $'stage libs-install\ninstalled cached packages/0'
run_ubuntu_case qq $'stage qq-install\ninstalled QQ via tuna/0'
run_ubuntu_case recover $'repaired\nstage qq-install\ninstalled QQ via tuna/0'
run_ubuntu_case blocked 'stage ubuntu-lock/1'
run_ubuntu_case space 'stage ubuntu-space/1'
run_ubuntu_case switch $'stage qq-install\ninstalled QQ via ustc/0'
