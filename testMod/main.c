#include "bindings/m10wasm.h"
#define constructWasiStr(s) ((m10wasm_string_t){(uint8_t*)s,sizeof(s)-1})

m10wasm_string_t modNameStr = constructWasiStr("gradientm1.0wasm testing mod");

void tickH(void) {
	static uint32_t tickCnt = 0;
	if (tickCnt<80) {
		tickCnt++;
		return;
	}
	tickCnt = 0;
	wasi_logging_logging_log(WASI_LOGGING_LOGGING_LEVEL_INFO, &modNameStr, &constructWasiStr("≈4 seconds have passed"));
}

void exports_m10wasm_main(void) {
	wasi_logging_logging_log(WASI_LOGGING_LOGGING_LEVEL_INFO, &modNameStr, &constructWasiStr("starting up epicly"));
	m10wasm_reg_hook(M10WASM_HOOK_TYPE_TICK,(uint32_t)&tickH);
}
