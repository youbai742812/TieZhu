#!/usr/bin/env bash
# Offline. The apt-get and timeout functions below never invoke a package manager.
set -Eeuo pipefail
umask 077
box=$(mktemp -d "${TMPDIR:-/tmp}/tztest.XXXXXXXX")
apt_work=
PREFIX=$box
source "$(dirname "$0")/../app/src/main/assets/mirror.sh"
mkdir -p "$PREFIX/etc/apt"
printf '%s\n' 'deb https://example.invalid/termux-main stable main' > "$PREFIX/etc/apt/sources.list"
trap 'drop_lists; rm -f "$box/etc/apt/sources.list"; rmdir "$box/etc/apt" "$box/etc" "$box"' EXIT

cancel() { :; }
say() { stage=$1; }
timeout() { shift 3; "$@"; }
apt-get() {
    local args=" $* "
    case "$testcase:$stage" in
        fallback:proot-tuna-download|fallback:proot-bfsu)
            echo 'E: Temporary failure resolving test mirror'; return 100 ;;
        locked:*) echo 'E: Could not get lock'; return 100 ;;
        timedout:*) return 124 ;;
        space:x11-install) echo 'No space left on device'; return 1 ;;
        prompt:proot-install) echo 'end of file on stdin at conffile prompt'; return 1 ;;
        interrupted:*) echo 'dpkg was interrupted'; return 100 ;;
        keys:*) echo 'NO_PUBKEY'; return 100 ;;
        unsupported:proot-install) echo 'E: Unspecified failure'; return 1 ;;
    esac
    if [[ $stage == *-download || $stage == *-install ]]; then
        if [[ $args != *" --no-install-recommends "* ]]; then return 100; fi
    fi
    if [[ $stage == *-install ]]; then
        if [[ $args != *" Dpkg::Options::=--force-confold "* ]]; then
            echo 'end of file on stdin at conffile prompt'
            return 100
        fi
        echo "Installed via $source"
    fi
    return 0
}

run_case() {
    local testcase=$1 component=$2 expected=$3 stage= rc=0
    local trace
    trace=$(
        if termux_packages "$component" dummy-package; then rc=0; else rc=1; fi
        printf 'result=%s/%s\n' "$rc" "$stage"
        drop_lists
    )
    if [[ $trace != *"$expected"* ]]; then
        printf 'FAIL %s\n%s\n' "$testcase" "$trace" >&2
        exit 1
    fi
    echo "OK $testcase"
}

run_case clean proot 'result=0/proot-install'
run_case fallback proot $'Installed via ustc\nresult=0/proot-install'
run_case locked proot 'result=1/pkg-lock'
run_case timedout x11 'result=1/pkg-timeout'
run_case space x11 'result=1/pkg-space'
run_case prompt proot 'result=1/pkg-config'
run_case interrupted proot 'result=1/pkg-interrupted'
run_case keys proot 'result=1/pkg-key'
run_case unsupported proot 'result=1/proot-install'
