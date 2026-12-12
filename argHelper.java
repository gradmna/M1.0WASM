///usr/bin/env jbang "$0" "$@" ; exit $?
import java.util.ArrayList;
import java.util.List;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class argHelper {
	public static void main(String[] __) throws IOException, InterruptedException {
		List<String> a = new ArrayList<String>();
		InputStream inpIO = new BufferedInputStream(System.in);
		ByteArrayOutputStream latest = null;
		int raw;
		int EOF = -1; // yes please
		boolean ending  = false;
		while (!(ending)) {
			raw = inpIO.read();
			ending = (raw==EOF);
			byte c = ending?10:((byte)raw); // if ending, c will be 10, triggering the push
			if ((latest==null)||(c==10)) {
				if (latest!=null) a.add(latest.toString(StandardCharsets.UTF_8));
				latest = new ByteArrayOutputStream();
				if (c==10) continue;
			}
			latest.write(c); // latest won't be added anyways if ending
		}
		ProcessBuilder procB = new ProcessBuilder(a).inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE); // wow i conveniently already have a List<String>
		Process proc = procB.start();
		proc.getOutputStream().close();
		System.exit(proc.waitFor());
	}
}
