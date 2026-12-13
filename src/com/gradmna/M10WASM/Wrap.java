//JAVAAGENT
//JAVA 8
//COMPILE_OPTIONS -source 1.5 -target 1.5 -Xlint:-options
//SOURCES Core.java
//DEPS org.ow2.asm:asm-tree:5.2
//FILES ../../../../mappings.tiny.gz

package com.gradmna.M10WASM;

import java.lang.instrument.Instrumentation;
import java.io.IOException;

import com.gradmna.M10WASM.Core;

public class Wrap {
    public static void premain(String __, Instrumentation tasty) {
        Core.init(tasty);
    }
}
