///usr/bin/env jbang "$0" "$@" ; exit $?
//DEPS me.lucko:jar-relocator:1.7

import me.lucko.jarrelocator.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class relocatorTool {
	private static String transform(String a, String b) {
		return String.format("com.gradmna.M10WASM.__forMod%s__.%s",a,b);
	}

	private static List<Relocation> relocations(String[][] inp, String use) {
		List<Relocation> a = new ArrayList<Relocation>();
		for (String b[] : inp) a.add(new Relocation(String.format("%s.%s",b[0],b[1]),transform(use,b[1])));
		return a;
	}

	public static void main(String[] a) throws Exception, IOException {
		if (a.length < 2) throw new Exception("need input/output jar and mod name");
		File b = new File(a[0]);
		File c = new File(String.format("%s.output%d.jar",a[0],System.currentTimeMillis()));
		String[] mine = new String[] {"com.gradmna","M10WASM"};
		new JarRelocator(b,c,relocations(new String[][] {{"org.objectweb","asm"},mine},a[1])).run();
		if (!(b.delete())) throw new Exception("cant delete old input"); // for the windows fellas…
		if (!(c.renameTo(b))) throw new Exception("cant move temporary output to input");
		System.err.println("well everything seems fine so yeah i guess");
		System.out.printf("%s", transform(a[1],mine[1]));
	}
}
