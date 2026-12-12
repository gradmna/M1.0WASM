#!/bin/sh
set -eu
if [ $# -lt 1 ]; then
	echo "usage: $0 <mod name> ...[jbang export options]" 1>&2
	exit 1
fi
a="$(printf "$1" | tr " " "_")"
shift
here="$(dirname "$(realpath "$0")")"
inP=$(mktemp -u)
mkfifo "$inP"
o=$(mktemp -u)
"$here"/jbang "$here"/argHelper.java < "$inP" > "$o" 2>&1 &
pid=$!
exec 3>"$inP"
printf "%b" "$here/jbang\nexport\nfatjar\n-O\n$here/$a.jar\n--force\n--fresh\n" >&3
while [ $# -gt 0 ]; do
	printf "%s\n%s\n" "-C" "$1" >&3
	shift
done
printf "%b" "$here/src/com/gradmna/M10WASM/Wrap.java" >&3
exec 3>&-
e=0
wait "$pid" || e=$?
cat "$o"
rm -f "$inP" "$o"
test $e -eq 0 || exit $e
"$here"/jbang "$here"/relocatorTool.java "$here"/$a.jar $a
mTmp=$(mktemp)
cat <<'EOF' > "$mTmp"
Can-Retransform-Classes: true
Can-Redefine-Classes: true
Premain-Class: com.gradmna.M10WASM.Wrap
EOF
jar ufm "$here/$a.jar" "$mTmp"
rm -f "$mTmp"
