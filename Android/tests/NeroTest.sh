#!/usr/bin/env bash
# Simulate interruptions at the NeroNet stage without a phone or a real account.
set -Eeuo pipefail
umask 077
root=$(mktemp -d "${TMPDIR:-/tmp}/tiezhu-nero.XXXXXXXX")
trap 'rm -f "$root"/{nero.log,nero.tar.gz,phase,stop,saved,requests};rmdir "$root"' EXIT
source "$(dirname "$0")/../app/src/main/assets/nero.sh"
cd "$root"
pkg=NeroNet-2.3.3-linux-arm64-with-node
box=$root
say(){ echo "$1" > phase; }
save(){ echo "$1" > saved; }
cancel(){ if [[ -e "$box/stop" ]]; then exit 0;fi; }
nero_trusted(){ [[ $mode == reuse || $mode == extract || $mode == space || $mode == switch ]]; }
wget(){
    [[ " $* " == *" --continue "* && " $* " == *" --https-only "* ]] || return 2
    if [[ "$*" == *api.github.com* ]]; then echo api >> requests; else echo direct >> requests; fi
    case "$mode" in
        switch)
            if [[ "$*" != *api.github.com* ]];then echo part >nero.tar.gz;return 4;fi
            [[ "$*" == *application/octet-stream* ]] || return 2 ;;
        drop) echo part >nero.tar.gz;return 4 ;;
        tls) echo 'ERROR: certificate not trusted';return 5 ;;
        cancel) touch stop;return 4 ;;
        space) echo 'No space left on device';return 3 ;;
    esac
    echo ok >> nero.tar.gz
}
tar(){
    case "$mode" in
        extract) echo 'permission denied';return 2 ;;
        damage) echo 'Unexpected EOF';return 2 ;;
    esac
    return 0
}
run_case(){
    local mode=$1 expected=$2 rc=0 actual
    rm -f nero.tar.gz stop
    : > requests
    echo qq > saved
    if [[ $mode == reuse ]];then echo cached > nero.tar.gz;fi
    (nero_install) || rc=$?
    actual="$(cat phase)/$(cat saved)/$rc/$(paste -sd, requests)"
    if [[ "$expected" != "$actual" ]];then printf 'FAIL %s: %s\n' "$mode" "$actual";exit 1;fi
    echo "OK NeroNet $mode"
}
run_case clean 'nero-extract/ready/0/direct'
run_case switch 'nero-extract/ready/0/direct,api'
run_case reuse 'nero-extract/ready/0/'
run_case drop 'nero-download/qq/1/direct,api'
run_case tls 'nero-tls/qq/1/direct,api'
run_case damage 'nero-damaged/qq/1/direct'
run_case extract 'nero-extract/qq/1/direct'
run_case space 'nero-space/qq/1/direct'
run_case cancel 'nero-download/qq/0/direct'
