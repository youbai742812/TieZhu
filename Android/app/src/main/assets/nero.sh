# Run in the private Ubuntu instance, with QQ already installed.
# The optional shared file is untrusted. Only accept this pinned upstream release.
nero_trusted() {
    printf '%s  %s\n' '00c60efaa5aad09e0e8c3d046c9576c5639017e071ab759a07dc61da61492215' "$1" | sha256sum --check --status
}

nero_fetch() {
    local route=$1 file=$2 log=$3 pid start=$SECONDS
    local -a args=(-nv --https-only --timeout=25 --tries=1 --continue -O "$file")
    if [[ $route == api ]]; then
        args+=(--header='Accept: application/octet-stream' 'https://api.github.com/repos/RinkaSK/NeroNet/releases/assets/919287006')
    else
        args+=("https://github.com/RinkaSK/NeroNet/releases/download/v2.3.3/$pkg.tar.gz")
    fi
    wget "${args[@]}" >"$log" 2>&1 &
    pid=$!
    while kill -0 "$pid" 2>/dev/null; do
        if [[ -e "$box/stop" ]] || (( SECONDS - start >= 180 )); then
            kill "$pid" 2>/dev/null || :
            wait "$pid" || :
            cancel
            return 1
        fi
        sleep 1
    done
    wait "$pid"
}

nero_install() {
    local file=nero.tar.gz shared=/opt/tiezhu-nero-import.tar.gz log="$box/nero.log"
    local route problem=nero-download pending=yes resumed=no
    if [[ -f "$shared" ]]; then
        say nero-import
        if nero_trusted "$shared"; then
            file=$shared
            pending=no
        else
            # Never execute an unrecognised package shared by the user.
            problem=nero-import-bad
        fi
    fi
    if [[ $pending == yes && -f "$file" ]]; then
        # A previous download or extraction failed. Reuse a complete archive.
        say nero-resume
        if nero_trusted "$file"; then pending=no; fi
    fi
    for route in direct api; do
        if [[ $pending == no ]]; then break; fi
        cancel
        if [[ -f "$file" ]]; then resumed=yes; else resumed=no; fi
        if [[ $route == api ]]; then say nero-api
        elif [[ $resumed == yes ]]; then say nero-resume
        else say nero-download
        fi
        if nero_fetch "$route" "$file" "$log"; then
            if [[ $resumed == yes ]] && ! nero_trusted "$file"; then
                # A bad prefix cannot be fixed by appending more bytes.
                rm -f "$file"
                problem=nero-damaged
                continue
            fi
            pending=no
            break
        fi
        if grep -Eqi 'No space left on device|ENOSPC|Disk quota exceeded' "$log"; then
            say nero-space
            return 1
        fi
        if grep -Eqi 'certificate|SSL connection|TLS connection' "$log"; then problem=nero-tls; fi
    done
    cancel
    if [[ $pending != no ]]; then say "$problem";return 1;fi
    say nero-extract
    if ! tar --no-same-owner -xzf "$file" >"$log" 2>&1; then
        if grep -Eqi 'No space left on device|ENOSPC|Disk quota exceeded' "$log"; then
            say nero-space
        elif [[ $file != "$shared" ]] && ! nero_trusted "$file"; then
            rm -f "$file"
            say nero-damaged
        fi
        return 1
    fi
    save ready
    # This is only the guest's own cache. Leave the original in Termux intact.
    rm -f nero.tar.gz "$log"
}
