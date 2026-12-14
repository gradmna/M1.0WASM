//SOURCES WASMTrap.java
//SOURCES WASMParseException.java
package com.gradmna.M10WASM.WASMEngine;

import com.gradmna.M10WASM.WASMEngine.WASMTrap;
import com.gradmna.M10WASM.WASMEngine.WASMParseException;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;

public class WASMEngine {
	LinkedHashMap<FuncRef, Fn> funcs = null;
	List<Section> coreWasm = null;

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

	private class Fn {
		WASMType abi;
		Instructions me;
	}

	private class Instructions extends ArrayList<Op> {
		public Instructions() {
			super();
		}
	}

	private class Op {
		long opcode;
		List<Long> args;
		Instructions inside;
	}

	private class StkItem {
		Object thing;

		public StkItem(int i32) {this.thing = i32;}
		public StkItem(long i64) {this.thing = i64;}
		public StkItem(float f32) {this.thing = f32;}
		public StkItem(double f64) {this.thing = f64;}
	}

	private class Stk extends ArrayList<StkItem> {
		public Stk() {
			super();
		}
	}

	private static void validateType(byte t) {
		switch ((int)t) {
			case 0x7f:
			case 0x7e:
			case 0x7d:
			case 0x7c: return;
			default: throw new WASMParseException("unknown value type");
		}
	}

	private class WASMType {
		byte form;
		List<Byte> params;
		Byte result = null;

		public void validate() {
			if (this.form!=0x60) throw new WASMParseException("unknown type form");
			for (byte p : this.params) WASMEngine.validateType(p);
			if (this.result!=null) WASMEngine.validateType((byte)this.result);
		}
	}

	private class MinMax {
		long min;
		long max;
		boolean gotMax;

		public MinMax(ArrayList<Long> ab) {
			this.gotMax = ab.size()>1;
			switch (ab.size()) {
				case 1:
					this.min = ab.get(0);
					this.max = this.min;
					break;
				case 2:
					this.min = ab.get(0);
					this.max = ab.get(1);
					if (this.min>this.max) throw new WASMParseException("min can't be max");
					break;
				default: throw new WASMParseException("impossible amount of args");
			}
		}

		public MinMax scale(long by) {
			this.min *= by;
			this.max *= by;
			return this; // chainable method, nice
		}
	}

	private long readU32(InputStream wasmIO) throws IOException {return this.readU32(wasmIO,32);}
	private long readU32(InputStream wasmIO, int len) throws IOException {
		len >>= 3;
		long o = 0;
		int cnt = 0;
		while (true) {
			if (cnt>=len) return o&0xffffffff;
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

	private List<Section> asSections(InputStream wasmIO) throws IOException {
		List<Section> o = new ArrayList<Section>();
		int rawSec;
		while ((rawSec=wasmIO.read())!=-1) {
			Section me = new Section();
			me.type = (byte)rawSec;
			long len = this.readLEB128(wasmIO);
			ByteArrayOutputStream data = new ByteArrayOutputStream();
			while (len>0) {
				int raw = wasmIO.read();
				if (raw==-1) throw new WASMParseException("wanted to read wasm section data, got eof");
				data.write((byte)raw);
				len--;
			}
			me.data = data.toByteArray();
			o.add(me);
			/*System.out.printf("read section %d of length %d…\n", me.type, data.size());
			StringBuilder builder = new StringBuilder();
			int idx = 0;
			while (idx < Math.min(1024,me.data.length)) {
				String unpad = Integer.toHexString(me.data[idx]&255);
				builder.append("00".substring(unpad.length())+unpad);
				idx++;
			}
			System.out.printf("first 1024 bytes:\n%s\n", builder.toString());*/
		}
		wasmIO.close();
		return o;
	}

	private Section findSection(List<Section> inp, byte which) {
		for (Section o : inp) if (o.type==which) return o;
		return null;
	}

	private MinMax readMinMax(InputStream wasmIO) throws IOException {
		int flag = wasmIO.read()+1;
		if (flag==0) throw new WASMParseException("wanted to read limits, got end of section");
		ArrayList<Long> o = new ArrayList<Long>();
		while (flag>0) {
			o.add(this.readLEB128(wasmIO));
			flag--;
		}
		return new MinMax(o);
	}

	/*private Instructions parseBytecode(byte[] inp) {
		// ...
	}*/

	public void parseBuf(InputStream wasmIO) throws IOException {
		if (readU32(wasmIO)!=0x6d736100) throw new WASMParseException("invalid magic");
		if (readU32(wasmIO,16)!=0x000d) throw new WASMParseException("unsupported version");
		if (readU32(wasmIO,16)!=0x0001) throw new WASMParseException("unsupported layer");
		System.out.println("consuming wasi component…");
		InputStream coreIO = new ByteArrayInputStream(this.findSection(this.asSections(wasmIO),(byte)1).data);
		if (readU32(coreIO)!=0x6d736100) throw new WASMParseException("invalid core magic");
		if (readU32(coreIO)!=0x00000001) throw new WASMParseException("unsupported core version");
		System.out.println("consuming core wasm…");
		this.coreWasm = this.asSections(coreIO);
		ArrayList<WASMType> funcTypes = new ArrayList<WASMType>();
		ArrayList<Long> myFnTypes = new ArrayList<Long>();
		MinMax tbl = null;
		MinMax myMem = null;
		for (Section s : this.coreWasm) {
			int tmp;
			InputStream sIO = new ByteArrayInputStream(s.data);
			switch ((int)s.type) {
				case 0: break;
				case 1:
					long typesToPerform = this.readLEB128(sIO); // thanks, wasm committee… /sarc
					while (typesToPerform>0) {
						WASMType t = new WASMType();
						tmp = sIO.read();
						if (tmp==-1) throw new WASMParseException("wanted to read type form, got end of section");
						t.form = (byte)tmp;
						long count = this.readLEB128(sIO);
						t.params = new ArrayList<Byte>();
						while (count>0) {
							tmp = sIO.read();
							if (tmp==-1) throw new WASMParseException("wanted to read type parameter type, got end of section");
							t.params.add((byte)tmp);
							count--;
						}
						count = this.readLEB128(sIO);
						if (count>1) throw new WASMParseException("i can't pick between multiple returns!");
						if (count==1) {
							tmp = sIO.read();
							if (tmp==-1) throw new WASMParseException("wanted to read type return type, got end of section");
							t.result = (byte)tmp;
						}
						t.validate();
						funcTypes.add(t);
						typesToPerform--;
					}
					break;
				case 2:
					long importsToPerform = this.readLEB128(sIO);
					while (importsToPerform>0) {
						// todo: use ALL of this shit
						long count = this.readLEB128(sIO);
						ByteArrayOutputStream nsBuf = new ByteArrayOutputStream();
						while (count>0) {
							tmp = sIO.read();
							if (tmp==-1) throw new WASMParseException("wanted to read import namespace name, got end of section");
							nsBuf.write((byte)tmp);
							count--;
						}
						String ns = nsBuf.toString();
						count = this.readLEB128(sIO);
						ByteArrayOutputStream thingBuf = new ByteArrayOutputStream();
						while (count>0) {
							tmp = sIO.read();
							if (tmp==-1) throw new WASMParseException("wanted to read import thing name, got end of section");
							thingBuf.write((byte)tmp);
							count--;
						}
						String thing = thingBuf.toString();
						int iType = sIO.read();
						if (iType==-1) throw new WASMParseException("wanted to read import thing type, got end of section");
						switch (iType) {
							case 0:
								System.out.printf("TODO: make use of this. function type: %d\n", this.readLEB128(sIO));
								break;
							case 1:
							case 2:
								if (iType==1) {
									if (sIO.read()!=0x70) throw new WASMParseException("bad import details (or got end of section)");
								}
								this.readMinMax(sIO); // sorry, no prints yet!
								break;
							case 3:
								int type = sIO.read();
								if (type==-1) throw new WASMParseException("wanted to read import details, got end of section");
								WASMEngine.validateType((byte)type);
								if (sIO.read()!=0) throw new WASMParseException("bad import details (or got end of section)");
								break;
							default: throw new WASMParseException("unknown import");
						}
						importsToPerform--;
					}
					break;
				case 3:
					long types = this.readLEB128(sIO);
					while (types>0) {
						myFnTypes.add(this.readLEB128(sIO));
						types--;
					}
					break;
				case 4:
					long tbls = this.readLEB128(sIO);
					if (tbls==0) break;
					if ((tbls+((tbl!=null)?1:0))>1) throw new WASMParseException("too much tables");
					if (sIO.read()!=0x70) throw new WASMParseException("bad table type (or got end of section)");
					tbl = this.readMinMax(sIO);
					break;
				case 5:
					long memories = this.readLEB128(sIO);
					if (memories==0) break;
					if ((memories+((myMem!=null)?1:0))>1) throw new WASMParseException("too much memory");
					myMem = this.readMinMax(sIO).scale(65536);
					break;
				// case 6:
				// too tired rn
				default: throw new WASMParseException(String.format("unknown core section type (#%d)",s.type));
			}
			System.out.printf("read section successfully!\n\ttype: %d; length: %d\n", s.type, s.data.length);
		}
		// throw new WASMException("mkay just for fun now");
		System.out.println("welp i guess everything loaded fine");
	}
}