#!/bin/sh
here="$(dirname "$(realpath "$0")")"
rm -rf "$here"/build/libc "$here"/sysroot
cmake -S libc -B "$here"/build/libc -DCMAKE_C_COMPILER=clang-22 -DCMAKE_AR=llvm-ar-22 -DCMAKE_C_FLAGS="-mcpu=mvp -mno-bulk-memory" -DTARGET_TRIPLE=wasm32-wasip2 -DCMAKE_INSTALL_PREFIX="$here"/sysroot
cmake --build "$here"/build/libc -j$(nproc)
cmake --install "$here"/build/libc
printf "\x1b[3;1mwait!\x1b[0m before building anything, please additionally run this (or an equivalent with \x1b[3msu - root -c\x1b[0m if you don't have \x1b[3msudo\x1b[0m):

sudo cp build/libc/wasi-sdk-builtins-prefix/src/wasi-sdk-builtins/wasm32-unknown-wasip2/libclang_rt.builtins.a /usr/lib/llvm-22/lib/clang/22/lib/wasm32-unknown-wasip2/libclang_rt.builtins.a
"