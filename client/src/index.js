import {
  Adb,
  AdbServerClient,
  AdbSubprocessNoneProtocol,
} from "@yume-chan/adb";
import { AdbServerNodeTcpConnector } from "@yume-chan/adb-server-node-tcp";
import {
  ReadableStream,
  SplitStringStream,
  TextDecoderStream,
  WritableStream,
} from "@yume-chan/stream-extra";
import { createReadStream } from "node:fs";
import { resolve } from "node:path";
import cpal from "node-cpal";

const adbClient = new AdbServerClient(
  new AdbServerNodeTcpConnector({ host: "127.0.0.1", port: 5037 }),
);
const [adbDevice] = await adbClient.getDevices();
if (!adbDevice) {
  console.warn("no adb device");
  process.exit(1);
}

const adb = new Adb(await adbClient.createTransport(adbDevice));

const sync = await adb.sync();
const ServerPath = "/data/local/tmp/micinjector.jar";
try {
  await sync.write({
    filename: ServerPath,
    file: ReadableStream.from(
      createReadStream(
        resolve(
          import.meta.dirname,
          "../../app/build/outputs/apk/debug/app-debug.apk",
        ),
      ),
    ),
  });
} finally {
  await sync.dispose();
}

const server = await adb.subprocess.spawn(
  ["app_process", "-cp", ServerPath, "/", "moe.chensi.micinjector.Main"],
  { protocols: [AdbSubprocessNoneProtocol] },
);
server.stdout
  .pipeThrough(new TextDecoderStream())
  .pipeThrough(new SplitStringStream("\n"))
  .pipeTo(
    new WritableStream({
      write(chunk) {
        const serverWritten = Number.parseInt(chunk);
        console.log(
          "client written",
          totalWrite,
          "server written",
          serverWritten,
          "delta",
          totalWrite - serverWritten,
        );
      },
    }),
  );
const serverWriter = server.stdin.getWriter();

// WTF: cpal supports WASAPI loopback capturing by creating input stream on output device
const audioDevice = cpal.getDefaultOutputDevice();
if (!audioDevice) {
  console.warn("no default output device");
  process.exit(1);
}
console.log("[client] default output device", audioDevice.name);

let totalWrite = 0;

// @ts-expect-error: node-cpal's type definition is wrong
const audioStream = cpal.createStream(
  audioDevice.deviceId,
  true,
  { channels: 2, sampleRate: 48000 },
  (data) => {
    const u16Buffer = new Int16Array(data.length);
    const u8Buffer = new Uint8Array(u16Buffer.buffer);

    for (let i = 0; i < data.length; i++) {
      u16Buffer[i] = data[i] * 0x8000;
    }

    serverWriter.write(u8Buffer);
    totalWrite += u8Buffer.length;
  },
);
