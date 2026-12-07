#!/usr/bin/env bash
# Demonstra os cinco programas usando o JAR da entrega.
set -eu
cd "$(dirname "$0")"
if command -v java >/dev/null; then
    jvm=java
elif [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    jvm="$JAVA_HOME/bin/java"
else
    for java_local in "$HOME"/Applications/JetBrains/jetbrains-toolbox-*/bin/jre/bin/java; do
        if [[ -x "$java_local" ]]; then jvm="$java_local"; break; fi
    done
fi
if [[ -z "${jvm:-}" ]]; then
    echo "Java 17 ou superior não encontrado. Confira JAVA_HOME." >&2
    exit 1
fi
compilador() { "$jvm" -jar dist/compilador.jar "$@"; }
tmp=$(mktemp -d)
trap 'rm -f "$tmp/programa.tam"; rmdir "$tmp"' EXIT
for fonte in code/apresentacao/*.txt; do
    printf '\n--- %s ---\n' "${fonte##*/}"
    cat "$fonte"
    printf '\n'
    case "${fonte##*/}" in
        0[123]_*)
            if compilador "$fonte" 2>&1; then
                echo "O exemplo inválido foi aceito." >&2
                exit 1
            else
                status=$?
                [[ $status == 1 ]] || exit "$status"
            fi ;;
        *)
            compilador --gerar "$fonte" "$tmp/programa.tam"
            cat "$tmp/programa.tam"
            echo "Saída do programa:"
            compilador --executar "$tmp/programa.tam" ;;
    esac
    if [[ "${1:-}" == "--pausar" && "$fonte" != */05_* ]]; then
        read -r -p "Pressione Enter para continuar..."
    fi
done
