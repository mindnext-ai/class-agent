from __future__ import annotations

import asyncio
import logging

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
logger = logging.getLogger("class-agent-worker")


async def run_worker_loop() -> None:
    """Background worker loop placeholder for Pass 2 transcription, re-embedding, and note refresh."""
    logger.info("Class Agent worker started (idle scaffold; Pass 2 queue wires in Week 2).")
    try:
        while True:
            await asyncio.sleep(10)
    except asyncio.CancelledError:
        logger.info("Worker shutting down cleanly.")


if __name__ == "__main__":
    asyncio.run(run_worker_loop())
