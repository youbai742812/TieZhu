# These options apply to this invocation only. Never rewrite a user's APT configuration.
drop_lists() {
    if [[ -n $apt_work && $apt_work == "$box"/apt.???????? ]]; then
        rm -rf -- "$apt_work"
        apt_work=
    fi
}
# Only classify the current APT operation. No log lines are sent to the app.
package_exec() {
    local log="$apt_work/apt.log" rc
    apt_issue=
    if LC_ALL=C "$@" 2>&1 | tee "$log"; then return 0; else rc=$?; fi
    if grep -Eqi 'No space left on device|not enough free space|ENOSPC' "$log"; then
        apt_issue=pkg-space
    elif grep -Eqi 'Could not get lock|Unable to acquire .*lock|lock .*held by|Unable to lock directory' "$log"; then
        apt_issue=pkg-lock
    elif grep -Eqi 'dpkg was interrupted|dpkg --configure -a' "$log"; then
        apt_issue=pkg-interrupted
    elif grep -Eqi 'end of file on stdin at conffile prompt|conffile prompt' "$log"; then
        apt_issue=pkg-config
    elif grep -Eqi 'CANNOT LINK EXECUTABLE|cannot locate symbol|unmet dependencies|held broken packages|dependency problems prevent configuration' "$log"; then
        apt_issue=pkg-deps
    elif grep -Eqi 'NO_PUBKEY|signatures could not be verified|repository .* is not signed|EXPKEYSIG' "$log"; then
        apt_issue=pkg-key
    elif grep -Eqi 'certificate verification failed|certificate is not trusted|certificate has expired' "$log"; then
        apt_issue=pkg-tls
    elif grep -Eqi 'could not resolve|temporary failure resolving' "$log"; then
        apt_issue=pkg-dns
    elif [[ $rc == 124 || $rc == 137 ]] || grep -Eqi 'timed out|connection timeout' "$log"; then
        apt_issue=pkg-timeout
    fi
    return "$rc"
}
package_fetch() {
    local phase=$1 source=$2 host
    shift 2
    apt_issue=
    say "$phase-$source"
    drop_lists
    apt_work=$(mktemp -d "$box/apt.XXXXXXXX") || return 1
    mkdir -p "$apt_work/lists/partial" "$apt_work/debs/partial" || return 1
    local list="$apt_work/active.list" main="$PREFIX/etc/apt/sources.list" extras="$PREFIX/etc/apt/sources.list.d"
    case "$source" in
        tuna) host=mirrors.tuna.tsinghua.edu.cn ;;
        bfsu) host=mirrors.bfsu.edu.cn ;;
        ustc) host=mirrors.ustc.edu.cn ;;
        original) host= ;;
        *) return 1 ;;
    esac
    if [[ -n $host ]]; then
        printf 'deb https://%s/termux/apt/termux-main stable main\n' "$host" > "$list" || return 1
        if [[ $phase == x11 ]]; then
            printf 'deb https://%s/termux/apt/termux-x11 x11 main\n' "$host" >> "$list" || return 1
        fi
        main=$list
        extras=-
    elif [[ $phase == x11 ]] && ! grep -qsE '^deb .* x11 main' "$extras/x11.list"; then
        # Include the upstream X11 channel just for the current installer.
        cat "$main" > "$list" || return 1
        printf '\ndeb https://packages.termux.dev/apt/termux-x11 x11 main\n' >> "$list"
        main=$list
    fi
    # RUN_COMMAND has no terminal. dpkg's openssl.cnf prompt ignores apt -y
    # and DEBIAN_FRONTEND. Preserve locally edited configuration on upgrades.
    local_opts=(--no-install-recommends -o Dpkg::Options::=--force-confold
         -o "Dir::Etc::sourcelist=$main" -o "Dir::Etc::sourceparts=$extras"
         -o "Dir::State::lists=$apt_work/lists" -o "Dir::Cache::archives=$apt_work/debs"
         -o Dir::Cache::pkgcache= -o Dir::Cache::srcpkgcache= -o Acquire::Retries=0
         -o Acquire::https::Timeout=14 -o Acquire::http::Timeout=14 -o Acquire::Languages=none
         -o APT::Update::Error-Mode=any -o Dpkg::Use-Pty=0 -o DPkg::Lock::Timeout=12)
    package_exec timeout -k 5 65 apt-get "${local_opts[@]}" update || return 1
    cancel
    say "$phase-$source-download"
    package_exec timeout -k 5 210 apt-get "${local_opts[@]}" --no-remove -y --download-only install "$@" || return 1
}
termux_packages() {
    local name=$1 source apt_issue=
    shift
    local -a local_opts=()
    for source in tuna bfsu ustc original; do
        cancel
        if package_fetch "$name" "$source" "$@"; then
            cancel
            say "$name-install"
            # Never retry a partially executed dpkg transaction on another mirror.
            if ! package_exec apt-get "${local_opts[@]}" --no-remove --no-download -y install "$@"; then
                if [[ -n $apt_issue ]]; then say "$apt_issue"; fi
                return 1
            fi
            drop_lists
            return 0
        fi
        case "$apt_issue" in pkg-lock|pkg-space|pkg-interrupted|pkg-config) break ;; esac
    done
    if [[ -n $apt_issue ]]; then say "$apt_issue"; fi
    return 1
}
base_image() {
    local root version
    for root in https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage https://mirrors.bfsu.edu.cn/ubuntu-cdimage https://cdimage.ubuntu.com; do
        case $root in
            *tuna*) say base-tuna ;;
            *bfsu*) say base-bfsu ;;
            *) say base-original ;;
        esac
        for version in 24.04.5 24.04.4; do
            cancel
            if fetch "$root/ubuntu-base/releases/24.04/release/ubuntu-base-$version-base-arm64.tar.gz"; then
                say base-install
                return 0
            fi
        done
    done
    return 1
}
