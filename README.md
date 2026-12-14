# GradientM1.0WASM (Gradient Minecraft 1.0 WebAssembly)

source code for the thing that turns my wasm powered mods to real java agents 

> [!WARNING]
> this is made for and tested on mc 1.0 *<u>only</u>*! expect unusual execution of M1.0WASM mods on 1.1 or above!

this uses a lot of stuff, including but not limited to: ASM (+tree), wasi-sdk, …

## build script usage

from [`build.sh`](build.sh):

```
dip@shit $ ./build.sh
invalid usage

usage:
./build.sh <where> wasi <flags...>
./build.sh <where> agent <jbang export options>
dip@shit $ 
```

recommended usage: (needs clang ≥22)

```
cargo install wasm-component-ld wit-bindgen-cli
./buildLibc.sh
# the command that ./buildLibc.sh told you to run…
./build.sh YourModName wasi # …
./build.sh YourModName agent -bootclasspath /home/dip/jdk1.5.0_22/jre/lib/rt.jar
```

> [!IMPORTANT]
> you should get jdk 1.5 (for java 5). sources are, but not limited to:
> 
> 	1. [the internet archive](https://archive.org/download/jdk-1_5_0_22-linux-i586/jdk-1_5_0_22-linux-amd64.bin)
> 	2. [oracle](https://www.oracle.com/java/technologies/java-archive-javase5-downloads.html)
