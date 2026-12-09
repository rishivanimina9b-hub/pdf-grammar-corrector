import logging
from threading import Thread

import webview
from werkzeug.serving import make_server

from APP.app import app


def main():
    server = make_server("127.0.0.1", 0, app, threaded=True)
    server_thread = Thread(target=server.serve_forever, daemon=True)
    server_thread.start()

    try:
        address = f"http://127.0.0.1:{server.server_address[1]}"
        webview.create_window(
            "PDF Grammar Corrector",
            address,
            width=1000,
            height=760,
            min_size=(380, 600),
        )
        webview.start(debug=False)
    finally:
        server.shutdown()
        server_thread.join(timeout=5)
        server.server_close()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO)
    main()
