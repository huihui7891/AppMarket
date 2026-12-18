package main

/*
#include <stdlib.h>
*/
import "C"

import (
	"fmt"
	"os"
	"sync"

	mihomo "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/hub"
	"github.com/metacubex/mihomo/hub/executor"
	"github.com/metacubex/mihomo/hub/route"
)

var version = "dev"
var coreMutex sync.Mutex
var running bool

func result(action func() error) (message *C.char) {
	defer func() {
		if failure := recover(); failure != nil {
			message = C.CString(fmt.Sprintf("mihomo: %v", failure))
		}
	}()
	if err := action(); err != nil {
		return C.CString(err.Error())
	}
	return C.CString("")
}

//export AppMarketCoreVersion
func AppMarketCoreVersion() *C.char { return C.CString(version) }

//export AppMarketCoreStart
func AppMarketCoreStart(directory, configPath *C.char) *C.char {
	coreMutex.Lock()
	defer coreMutex.Unlock()
	return result(func() error {
		if running {
			return fmt.Errorf("mihomo is already running")
		}
		route.SetEmbedMode(true)
		mihomo.SetHomeDir(C.GoString(directory))
		mihomo.SetConfig(C.GoString(configPath))
		configBytes, err := os.ReadFile(C.GoString(configPath))
		if err != nil {
			return err
		}
		if err = hub.Parse(configBytes); err != nil {
			return err
		}
		running = true
		return nil
	})
}

//export AppMarketCoreStop
func AppMarketCoreStop() *C.char {
	coreMutex.Lock()
	defer coreMutex.Unlock()
	return result(func() error {
		if running {
			if err := hub.Parse([]byte("mixed-port: 0\nmode: global\nlog-level: warning\nexternal-controller: \"\"\n")); err != nil {
				return err
			}
			executor.Shutdown()
			running = false
		}
		return nil
	})
}

func main() {}
