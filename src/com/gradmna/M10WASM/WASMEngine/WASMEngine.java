//SOURCES WASMException.java
//SOURCES WASMParseException.java
package com.gradmna.M10WASM.WASMEngine;

import com.gradmna.M10WASM.WASMEngine.WASMException;
import com.gradmna.M10WASM.WASMEngine.WASMParseException;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;

public class WASMEngine {
	LinkedHashMap<FuncRef, byte[]> funcs = null;
	List<Section> sections = null;
	
	private class FuncRef {
		int idx;
		String name = null;
		
		public FuncRef(int idx) {
			this.idx = idx;
		}
	}

	private class Section {
		byte type;
		byte[] data;
	}

	private long readU32(InputStream wasmIO) throws IOException {return this.readU32(wasmIO,32);}
	private long readU32(InputStream wasmIO, int len) throws IOException {
		len >>= 3;
		long o = 0;
		int cnt = 0;
		while (true) {
			if (cnt>=len) return o;
			if (cnt>=4) throw new WASMParseException("can't fit >4 bytes on a u32");
			int c = wasmIO.read();
			if (c==-1) throw new WASMParseException(String.format("wanted to read %d more bytes out of %d, got eof",len-cnt,len));
			o |= ((long)c)<<(cnt<<3);
			cnt++;
		}
	}
	
	private long readLEB128(InputStream wasmIO) throws IOException {
		long o = 0;
		int cnt = 0;
		boolean read = true;
		while (read) {
			if ((cnt*7)>=32) throw new WASMParseException("can't fit >4 bytes on a u32");
			int c = wasmIO.read();
			if (c==-1) throw new WASMParseException("wanted to read leb128, got eof");
			o |= ((long)(c&127))<<Math.max((cnt<<3)-cnt,0);
			read = ((c>>7)!=0);
			cnt++;
		}
		return o;
	}

	public void parseBuf(InputStream wasmIO) throws IOException {
		if (readU32(wasmIO)!=0x6d736100) throw new WASMParseException("invalid magic");
		if (readU32(wasmIO,16)!=0x000d) throw new WASMParseException("unsupported version");
		if (readU32(wasmIO,16)!=0x0001) throw new WASMParseException("unsupported layer");
		sections = new ArrayList<Section>();
		int rawSec;
		while ((rawSec=wasmIO.read())!=-1) {
			Section me = new Section();
			me.type = (byte)rawSec;
			long len = readLEB128(wasmIO);
			ByteArrayOutputStream data = new ByteArrayOutputStream();
			while (len>0) {
				int raw = wasmIO.read();
				if (raw==-1) throw new WASMParseException("wanted to read wasm section data, got eof");
				data.write((byte)raw);
				len--;
			}
			me.data = data.toByteArray();
			sections.add(me);
			System.out.printf("read section %d of length %d…\n", me.type, data.size());
			StringBuilder builder = new StringBuilder();
			int idx = 0;
			while (idx < Math.min(32,me.data.length)) {
				String unpad = Integer.toHexString(me.data[idx]);
				builder.append("00".substring(unpad.length())+unpad);
				idx++;
			}
			System.out.printf("first 32 bytes:\n%s\n", builder.toString());
		}
		// throw new WASMException("mkay just for fun now");
		System.out.println("welp i guess everything loaded fine");
	}
}