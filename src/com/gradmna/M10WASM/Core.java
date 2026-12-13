//SOURCES WASMEngine/WASMEngine.java

package com.gradmna.M10WASM;

import com.gradmna.M10WASM.WASMEngine.*;

import java.lang.instrument.Instrumentation;
import java.io.IOException;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public class Core {
    public static void init(Instrumentation tasty) {
    	try {
	    	WASMEngine wasm = new WASMEngine();
	    	wasm.parseBuf(Core.class.getResourceAsStream("/runThis.wasm"));
	    } catch (IOException __) {
	    	System.err.println("cant open the wasm :(");
	    	return;
	    }
	    System.out.println("wasm opened successfully");
        System.out.println("i'm actually supposed to do smth here, awesome");
    }
}