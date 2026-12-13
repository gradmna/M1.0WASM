#include "bindings/base.h"
#define constructWasiStr(s) ((base_string_t){(uint8_t*)s,sizeof(s)-1})

void exports_base_main(void) {
	wasi_logging_logging_log(WASI_LOGGING_LOGGING_LEVEL_INFO, &constructWasiStr("testing mod"), &constructWasiStr("starting up epicly"));
}
