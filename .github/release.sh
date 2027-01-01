#!/usr/bin/env bash
# I passi di .github/workflows/release.yml. Chiave e password arrivano solo al passo "firma" e non si stampano mai.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO=${GITHUB_REPOSITORY:-gipasipoca-source/Wavely}
TMP=${RUNNER_TEMP:-/tmp}/wavely-release
OUT=app/build/outputs/apk/release
VERSIONE=$(sed -nE "s/^ *versionName '([^']+)'.*/\1/p" app/build.gradle)
CODICE=$(sed -nE 's/^ *versionCode ([0-9]+).*/\1/p' app/build.gradle)
APK=$TMP/Wavely-$VERSIONE.apk
mkdir -p "$TMP"

errore() { echo "::error::$*"; exit 1; }

# L'ultima versione degli strumenti di Android installati (apksigner, aapt2, zipalign).
strumento() {
    local d
    d=$(ls -d "$ANDROID_HOME"/build-tools/*/ | grep -vE 'rc|beta' | sort -V | tail -1)
    "$d$@"
}

impronta() { strumento apksigner verify --print-certs "$1" | sed -nE 's/^.*certificate SHA-256 digest: ([0-9a-f]{64})$/\1/p' | sort -u; }
campo() { strumento aapt2 dump badging "$1" | sed -nE "s/^package:.* $2='([^']*)'.*/\1/p"; }

firma_con() { # file della chiave; la password è in KS_PASS
    strumento zipalign -c -P 16 4 "$OUT/app-release-unsigned.apk" || errore "APK non allineato"
    strumento apksigner sign --ks "$1" --ks-key-alias wavely --ks-pass env:KS_PASS --key-pass env:KS_PASS \
        --out "$APK" "$OUT/app-release-unsigned.apk" || errore "Firma non riuscita: FIRMA_CHIAVE o FIRMA_PASSWORD non sono giuste"
    rm -f "$APK.idsig"
}

case "${1:-}" in
versione)
    [[ $VERSIONE =~ ^[0-9]+(\.[0-9]+)*$ && -n $CODICE ]] || errore "Versione non leggibile in app/build.gradle"
    uscite=$(gh api "repos/$REPO/releases?per_page=100" --jq '.[] | select(.draft | not) | .tag_name')
    nuova=si
    if grep -qxF -- "$VERSIONE" <<<"$uscite"; then nuova=no; fi
    echo "nuova=$nuova" >>"${GITHUB_OUTPUT:-/dev/stdout}"
    echo "::notice::Versione $VERSIONE (versionCode $CODICE), da pubblicare: $nuova"
    ;;
firma)
    [[ -n ${CHIAVE:-} && -n ${PASSWORD:-} ]] || errore "Mancano i segreti FIRMA_CHIAVE e FIRMA_PASSWORD (Settings, Secrets and variables, Actions)"
    umask 077
    trap 'rm -f "$TMP/chiave.jks"' EXIT
    # Il copia e incolla dal telefono può aggiungere spazi o a capo.
    tr -d '[:space:]' <<<"$CHIAVE" | base64 -d >"$TMP/chiave.jks" 2>/dev/null || errore "FIRMA_CHIAVE non è stata copiata per intero"
    KS_PASS=$(tr -d '[:space:]' <<<"$PASSWORD")
    export KS_PASS
    firma_con "$TMP/chiave.jks"
    ;;
firma-di-prova)
    trap 'rm -f "$TMP/prova.jks"' EXIT
    rm -f "$TMP/prova.jks"
    export KS_PASS=soloprova
    keytool -genkeypair -keystore "$TMP/prova.jks" -alias wavely -keyalg RSA -keysize 2048 -validity 2 \
        -dname CN=Prova -storepass:env KS_PASS -keypass:env KS_PASS
    firma_con "$TMP/prova.jks"
    ;;
controlla)
    [[ $(campo "$APK" name) == it.valori.wavely && $(campo "$APK" versionName) == "$VERSIONE" && $(campo "$APK" versionCode) == "$CODICE" ]] ||
        errore "L'APK non corrisponde alla versione $VERSIONE ($CODICE)"

    # Confronto con l'ultima release: senza la stessa firma e un versionCode più alto Android rifiuta l'aggiornamento.
    rm -rf "$TMP/prima" && mkdir "$TMP/prima"
    prima=$(gh api "repos/$REPO/releases/latest" --jq .tag_name)
    vecchio=$TMP/prima/$prima.apk
    curl -sSfL --retry 3 -o "$vecchio" \
        "$(gh api "repos/$REPO/releases/latest" --jq '[.assets[] | select(.name | endswith(".apk"))][0].browser_download_url')"
    ((CODICE > $(campo "$vecchio" versionCode))) || errore "versionCode $CODICE non è più alto di quello della $prima"
    [[ $(printf '%s\n' "$prima" "$VERSIONE" | sort -V | tail -1) == "$VERSIONE" ]] || errore "$VERSIONE non è più recente della $prima"
    nuova=$(impronta "$APK")
    [[ -n $nuova ]] || errore "APK senza firma valida"
    if [[ ${PROVA:-} != si ]]; then
        [[ $nuova == "$(impronta "$vecchio")" ]] || errore "La firma non è quella della $prima: controlla FIRMA_CHIAVE"
    fi

    # Le note: novità scritte a mano, avviso di Play Protect, impronta del file.
    note=release/$VERSIONE.md
    [[ -f $note ]] || errore "Manca $note con le novità"
    grep -q '^## Novità' "$note" && grep -q "^## What's new" "$note" || errore "In $note servono i titoli «## Novità» e «## What's new»"
    { cat "$note"; echo; cat release/avviso.md; echo; echo "SHA-256: $(sha256sum "$APK" | cut -d' ' -f1)"; } >"$TMP/note.md"
    cat "$TMP/note.md"
    ;;
pubblica)
    # gh prepara una bozza, carica l'APK e solo alla fine la rende visibile: l'app non trova mai una release senza file.
    gh release create "$VERSIONE" "$APK" --repo "$REPO" --target "$GITHUB_SHA" --title "Wavely $VERSIONE" --notes-file "$TMP/note.md" --latest
    ;;
*)
    errore "Passo sconosciuto: ${1:-}"
    ;;
esac
