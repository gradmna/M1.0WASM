#!/bin/sh
set -eu

usage() {
	cat <<EOF 1>&2
invalid usage

usage:
$0 <where> wasi <flags...>
$0 <where> agent <jbang export options>
EOF
	exit 1
}

buildWasi() {
	test -d "$here"/sysroot || {
		printf "please run \x1b[3m$here/buildLibc.sh\x1b[0m!\n"
		exit 1
	}
	bPath=bindings
	rm -rf "$dir"/$bPath
	wit-bindgen c "$here"/wit --out-dir "$dir"/$bPath
	inP="$(mktemp -u)"
	mkfifo "$inP"
	o="$(mktemp -u)"
	cd "$dir"
	"$here"/jbang "$here"/argHelper.java < "$inP" > "$o" 2>&1 &
	pid=$!
	exec 3>"$inP"
	printf "%b" "$(which clang-22)\n--target=wasm32-wasip2\n-mexec-model=reactor\n-mcpu=mvp\n-Wl,--export-table\n--sysroot=$here/sysroot\n-I$dir/$bPath\n" >&3
	while [ $# -gt 0 ]; do
		printf "%s\n" "$1" >&3
		shift
	done
	find "$bPath" "(" -iname "*.c" -o -iname "*.o" ")" | head -c -1 >&3
	printf "%b" "\n-o\n$name.wasm" >&3
	exec 3>&-
	cd "$pwd"
	e=0
	wait "$pid" || e=$?
	cat "$o"
	rm -f "$inP" "$o"
	# rm -rf "$dir/$bPath"
	test $e -eq 0 || exit $e
}

buildJar() {
	test -f "$dir/$name".wasm || {
		printf "please run \x1b[3m$here/build.sh wasi \"%q\" ...\x1b[0m!\n" "$dir"
		exit 1
	}
	inP="$(mktemp -u)"
	mkfifo "$inP"
	o="$(mktemp -u)"
	"$here"/jbang "$here"/argHelper.java < "$inP" > "$o" 2>&1 &
	pid=$!
	exec 3>"$inP"
	printf "%b" "$here/jbang\nexport\nfatjar\n-O\n$dir/$name.jar\n--force\n--fresh\n" >&3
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
	cTmp=$(mktemp -u)
	mTmp=$(mktemp -u)
	"$here"/jbang "$here"/relocatorTool.java "$dir/$name.jar" "$(printf "$name" | tr " " "_")" 1>"$cTmp"
	myCls=$(cat "$cTmp")
	cat <<EOF > "$mTmp"
Can-Retransform-Classes: true
Can-Redefine-Classes: true
Premain-Class: $myCls.Wrap
EOF
	jar ufm "$dir/$name.jar" "$mTmp"
	mv "$dir/$name".wasm runThis.wasm
	jar uf "$dir/$name.jar" runThis.wasm
	rm -f "$mTmp" "$cTmp" runThis.wasm
}

test $# -ge 2 || usage
test "$2" = wasi || test "$2" = agent || usage
dir="$1"
name="$(basename "$(realpath "$1")")"
shift
here="$(dirname "$(realpath "$0")")"
pwd="$(pwd)"

cmd="$1"
shift
if [ "$cmd" = "wasi" ]; then
	buildWasi "$@"
	exit 0
fi
buildJar "$@"
