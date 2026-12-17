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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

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

	private class WASMNum {
		Object thing;

		public WASMNum(int i32) {this.thing = i32;}
		public WASMNum(long i64) {this.thing = i64;}
		public WASMNum(float f32) {this.thing = f32;}
		public WASMNum(double f64) {this.thing = f64;}
		public WASMNum() {}
	}

	private class Stk extends ArrayList<WASMNum> {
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

		public void normalizeMem() {
			if (Math.max(this.max,this.min)>256) throw new WASMParseException("memory is too large");
			if (!(this.gotMax)) this.max = 256;
			this.min *= 65536;
			this.max *= 65536;
		}
	}

	public interface ExpType {
		String TBL = "tbl";
		String FUNC = "func";
		String MEM = "mem";
		String GLOB = "glob";
	}

	private class Export {
		String type;
		long idx;
	}

	private static class RLECompBuf {
		private static class RLESeg {
			long len;
			byte what = 0;
		}

		public ArrayList<RLECompBuf.RLESeg> segments;

		public RLECompBuf() {this.segments = new ArrayList<RLECompBuf.RLESeg>();}

		public RLECompBuf(InputStream datIO, long len) throws IOException {
			this();
			RLECompBuf.RLESeg seg = null;
			while (len>0) {
				len--;
				int ch = datIO.read();
				if (ch==-1) throw new WASMParseException(String.format("wanted to compress %d more bytes, got end of data", len));
				byte c = (byte)ch;
				if ((seg==null)||(seg.what!=c)) {
					if (seg!=null) this.segments.add(seg);
					seg = new RLECompBuf.RLESeg();
					seg.what = c;
				}
				seg.len++;
			}
			if (seg!=null) this.segments.add(seg);
		}

		public static RLECompBuf zero(long len) {
			RLECompBuf me = new RLECompBuf();
			RLECompBuf.RLESeg seg = new RLECompBuf.RLESeg();
			seg.len = len;
			me.segments.add(seg);
			return me;
		}

		public static RLECompBuf fromBAOS(ByteArrayOutputStream baos) throws IOException {
			byte[] buf = baos.toByteArray();
			return new RLECompBuf(new ByteArrayInputStream(buf),buf.length);
		}
	}

	private class FuckItWeBallWASMMemory {
		MinMax guidelines;
		RLECompBuf thing;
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
		return readLEB128(wasmIO,false,false);
	}

	private long readLEB128(InputStream wasmIO, boolean do64) throws IOException {
		return readLEB128(wasmIO,do64,false);
	}

	private long readLEB128(InputStream wasmIO, boolean do64, boolean signExt) throws IOException {
		long o = 0;
		int cnt = 0;
		boolean read = true;
		boolean signFlag = false;
		while (read) {
			int c = wasmIO.read();
			if (c==-1) throw new WASMParseException("wanted to read leb128, got eof");
			o |= ((long)(c&127))<<Math.max((cnt<<3)-cnt,0);
			read = ((c>>7)!=0);
			signFlag = (((c>>6)&1)!=0);
			cnt++;
		}
		int times7 = cnt*7;
		if (!(do64)) {
			o &= 0xffffffffL;
			times7 = Math.min(32,cnt*7);
		}
		if ((signExt)&&(signFlag)) o |= (~((long)0))<<times7;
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

	public interface OpType {
		int TRAP /********/ = 0x00;
		int NOOP /********/ = 0x01;
		// block?
		int END /*********/ = 0x0b;
		int GLOBAL_GET /**/ = 0x23;
		int I32_CONST /***/ = 0x41;
		int I64_CONST /***/ = 0x42;
		int F32_CONST /***/ = 0x43;
		int F64_CONST /***/ = 0x44;
	}

	private class Op {
		int opcode;
		ArrayList<WASMNum> args;
		Instructions inside = null;

		public void addArg(WASMNum n) {
			if (this.args==null) this.args = new ArrayList<WASMNum>();
			this.args.add(n);
		}
	}

	private Instructions parseBytecode(InputStream insIO, boolean untilEnd) throws IOException {
		int raw;
		Instructions flat = new Instructions();
		boolean endHit = false;
		while ((!((untilEnd)&&(endHit)))&&((raw=insIO.read())!=-1)) {
			Op o = new Op(); // Op op Op
			o.opcode = raw;
			switch (raw) {
				case OpType.END:
					if (untilEnd) endHit = true;
					break;
				case OpType.GLOBAL_GET:
					o.addArg(new WASMNum(this.readLEB128(insIO)));
					break;
				case OpType.I32_CONST:
				case OpType.I64_CONST:
					boolean do64 = (raw==OpType.I64_CONST);
					long i64 = this.readLEB128(insIO,do64,true);
					if (do64) {
						o.addArg(new WASMNum(i64));
						break;
					}
					o.addArg(new WASMNum((int)i64));
					break;
				case OpType.F32_CONST:
				case OpType.F64_CONST:
					ByteArrayOutputStream ieee = new ByteArrayOutputStream();
					int count = ((raw==OpType.F32_CONST)?1:2)*4;
					while (count>0) {
						int tmp = insIO.read();
						if (tmp==-1) throw new WASMParseException("tried to read immediate, got end of code");
						ieee.write((byte)tmp);
						count--;
					}
					ByteBuffer view = ByteBuffer.wrap(ieee.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
					WASMNum n = new WASMNum();
					n.thing = (raw==OpType.F32_CONST)?view.getFloat():view.getDouble();
					o.addArg(n);
					break;
				default:
					switch (raw) {
						case 0xfc:
							int tmp = insIO.read();
							if (tmp==-1) throw new WASMParseException("tried to fully read bulk-memory instruction, got end of code");
							raw = (raw<<8)|tmp;
							// todo: add bulk memory instruction handling
							break;
						default: throw new WASMParseException("unknown instruction");
					}
					break;
			}
			flat.add(o);
		}
		return flat;
	}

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
		ArrayList<Long> imFnTypes = new ArrayList<Long>();
		ArrayList<Long> myFnTypes = new ArrayList<Long>();
		ArrayList<Instructions> funcs = new ArrayList<Instructions>();
		MinMax tbl = null;
		Object myMem = null; // hehe
		ArrayList<WASMNum> imGlob = new ArrayList<WASMNum>();
		ArrayList<WASMNum> myGlob = new ArrayList<WASMNum>();
		ArrayList<Boolean> myGlobMut = new ArrayList<Boolean>();
		ArrayList<Export> exps = new ArrayList<Export>();
		ArrayList<Long> insideTbl = new ArrayList<Long>();
		ArrayList<ArrayList<Object>> theseClassesPissedMeOffTooMuch = new ArrayList<ArrayList<Object>>();
		for (Section s : this.coreWasm) {
			int tmp;
			InputStream sIO = new ByteArrayInputStream(s.data);
			switch ((int)s.type) {
				case 0:
					try {
						while (sIO.read()!=-1) continue;
					} catch (IOException __) {}
					break;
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
								imFnTypes.add(this.readLEB128(sIO)); // ez
								break;
							case 1:
							case 2:
								if (iType==1) {
									if (sIO.read()!=0x70) throw new WASMParseException("bad import details (or got end of section)");
								}
								Object toChk = (iType==1)?tbl:myMem;
								if (toChk!=null) throw new WASMParseException(String.format("too much %s",(iType==1)?"tables":"memory"));
								MinMax mm = this.readMinMax(sIO);
								if (iType==1) {
									tbl=mm;
									break;
								}
								myMem=mm;
								break;
							case 3:
								int type = sIO.read();
								if (type==-1) throw new WASMParseException("wanted to read import details, got end of section");
								WASMEngine.validateType((byte)type);
								if (sIO.read()!=0) throw new WASMParseException("bad import details (or got end of section)");
								switch (type) {
									case 0x7f:
										int _n = 0;
										imGlob.add(new WASMNum(_n));
										break;
									case 0x7e:
										long __n = 0;
										imGlob.add(new WASMNum(__n));
										break;
									case 0x7d:
										float ___n = 0;
										imGlob.add(new WASMNum(___n));
										break;
									case 0x7c:
										double ____n = 0;
										imGlob.add(new WASMNum(____n));
										break;
								}
								break;
							default: throw new WASMParseException("unknown import type");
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
					myMem = this.readMinMax(sIO);
					break;
				case 6:
					/*StringBuilder builder = new StringBuilder();
					int idx = 0;
					while (idx < s.data.length) {
						String unpad = Integer.toHexString(s.data[idx]&255);
						if (idx>0) builder.append(" ");
						builder.append("00".substring(unpad.length())+unpad);
						idx++;
					}
					System.out.printf("this section:\n%s\n", builder.toString());*/
					long globs = this.readLEB128(sIO);
					while (globs>0) {
						int type = sIO.read();
						if (type==-1) throw new WASMParseException("wanted to read global type, got end of section");
						WASMEngine.validateType((byte)type);
						int mut = sIO.read();
						if ((mut==-1)||((mut>>1)!=0)) throw new WASMParseException("bad global details (or got end of section)");
						Instructions initExpr = this.parseBytecode(sIO,true);
						int firstOpcode = initExpr.get(0).opcode;
						if ((initExpr.size()!=2)||((firstOpcode!=OpType.GLOBAL_GET)&&(((firstOpcode!=OpType.I32_CONST)&&(firstOpcode!=OpType.I64_CONST))&&((firstOpcode!=OpType.F32_CONST)&&(firstOpcode!=OpType.F64_CONST))))) throw new WASMParseException("bad wasm expression");
						if (initExpr.get(1).opcode!=OpType.END) throw new WASMParseException("sanity check failed");
						WASMNum glob = initExpr.get(0).args.get(0);
						if (firstOpcode==OpType.GLOBAL_GET) {
							int intified = (int)((long)((Long)glob.thing)); // explicit unbox and then cast
							ArrayList<WASMNum> where = imGlob;
							if (intified>=imGlob.size()) {
								intified -= imGlob.size();
								if (myGlobMut.get(intified)) throw new WASMParseException("can't set global initial value to mutable global");
								where = myGlob;
							}
							glob = where.get(intified);
						}
						myGlobMut.add(mut!=0);
						myGlob.add(glob);
						globs--;
					}
					break;
				case 7:
					long expsDoing = this.readLEB128(sIO);
					while (expsDoing>0) {
						Export exp = new Export();
						long count = this.readLEB128(sIO);
						ByteArrayOutputStream nmBuf = new ByteArrayOutputStream();
						while (count>0) {
							tmp = sIO.read();
							if (tmp==-1) throw new WASMParseException("wanted to read export name, got end of section");
							nmBuf.write((byte)tmp);
							count--;
						}
						String key = nmBuf.toString();
						tmp = sIO.read();
						if (tmp==-1) throw new WASMParseException("wanted to read export type, got end of section");
						exp.idx = this.readLEB128(sIO);
						switch (tmp) {
							case 0:
								exp.type = ExpType.FUNC;
								break;
							case 1:
								exp.type = ExpType.TBL;
								break;
							case 2:
								exp.type = ExpType.MEM;
								break;
							case 3:
								exp.type = ExpType.GLOB;
								break;
							default: throw new WASMParseException("unknown export type");
						}
						exps.add(exp);
						expsDoing--;
					}
					break;
				case 8: throw new WASMParseException("no i will not do the start section thank you");
				case 9:
					long stuffInTbl = this.readLEB128(sIO);
					while (stuffInTbl>0) {
						long flag = this.readLEB128(sIO);
						if ((flag!=0)&&(flag!=2)) throw new WASMParseException("bad section 9 data");
						if ((flag==2)&&(this.readLEB128(sIO)!=0)) throw new WASMParseException("bad section 9 data");
						Instructions offsetExpr = this.parseBytecode(sIO,true);
						int firstOpcode = offsetExpr.get(0).opcode;
						if ((offsetExpr.size()!=2)||(firstOpcode!=OpType.I32_CONST)) throw new WASMParseException("bad wasm expression");
						if (offsetExpr.get(1).opcode!=OpType.END) throw new WASMParseException("sanity check failed");
						int off = (Integer)(offsetExpr.get(0).args.get(0).thing);
						if ((flag==2)&&(sIO.read()!=0)) throw new WASMParseException("bad section 9 data (or got end of section)");
						long evenMoreStuffInTbl = this.readLEB128(sIO);
						while (evenMoreStuffInTbl>0) {
							insideTbl.add(this.readLEB128(sIO));
							evenMoreStuffInTbl--;
						}
						stuffInTbl--;
					}
					break;
				case 10:
					long codes = this.readLEB128(sIO);
					System.out.println("later alligator");
					break;
				case 11:
					long datas = this.readLEB128(sIO);
					while (datas>0) {
						if (this.readLEB128(sIO)!=0) throw new WASMParseException("unsupported flag (or got end of section)");
						// literally yanked from section 9 ↓
						Instructions offsetExpr = this.parseBytecode(sIO,true);
						int firstOpcode = offsetExpr.get(0).opcode;
						if ((offsetExpr.size()!=2)||(firstOpcode!=OpType.I32_CONST)) throw new WASMParseException("bad wasm expression");
						if (offsetExpr.get(1).opcode!=OpType.END) throw new WASMParseException("sanity check failed");
						// literally yanked from section 9 ↑
						ArrayList<Object> data = new ArrayList<Object>();
						data.add(offsetExpr.get(0).args.get(0).thing);
						data.add(new RLECompBuf(sIO, this.readLEB128(sIO)));
						theseClassesPissedMeOffTooMuch.add(data);
						datas--;
					}
					break;
				case 12:
					this.readLEB128(sIO);
					break;
				default: throw new WASMParseException(String.format("unknown core section type (#%d)",s.type));
			}
			try {
				if (sIO.read()!=-1) System.out.println("this section wasn't fully read! todo: make this trigger a WASMParseException");
			} catch (IOException __) {} // dont bubble up IOException if read failed
			System.out.printf("read section successfully!\n\ttype: %d; length: %d\n", s.type, s.data.length);
		}
		if (myMem!=null) {
			((MinMax)myMem).normalizeMem();
			FuckItWeBallWASMMemory newMem = new FuckItWeBallWASMMemory();
			newMem.guidelines = (MinMax)myMem;
			myMem = newMem;
			((FuckItWeBallWASMMemory)myMem).thing = RLECompBuf.zero(((FuckItWeBallWASMMemory)myMem).guidelines.min);
		}
		// throw new WASMException("mkay just for fun now");
		System.out.println("welp i guess everything loaded fine");
	}
}