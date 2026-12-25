from __future__ import annotations

import asyncio
import inspect
from typing import Awaitable, Callable

from schemas.hud_schemas import HudStateEvent
from schemas.runtime_state import AssistantState, LocalCommand

StateChangeCallback = Callable[[HudStateEvent], Awaitable[None] | None]


class ListeningStateMachine:
    def __init__(
        self,
        active_listen_sec: float = 10.0,
        on_state_change: StateChangeCallback | None = None,
    ) -> None:
        self._active_listen_sec = max(0.05, float(active_listen_sec))
        self._on_state_change = on_state_change
        self._lock = asyncio.Lock()

        self._state: AssistantState = AssistantState.SLEEPING
        self._show_box: bool = False
        self._followup_deadline: float | None = None
        self._timer_task: asyncio.Task[None] | None = None
        self._timer_gen: int = 0
        self._query_gen: int = 0

    @property
    def query_gen(self) -> int:
        return self._query_gen

    @property
    def state(self) -> AssistantState:
        return self._state

    @property
    def show_box(self) -> bool:
        return self._show_box

    @property
    def remaining_sec(self) -> float:
        if self._state != AssistantState.FOLLOWUP or self._followup_deadline is None:
            return 0.0
        try:
            loop = asyncio.get_running_loop()
            return max(0.0, self._followup_deadline - loop.time())
        except RuntimeError:
            return 0.0

    async def on_tap_or_wake(self) -> AssistantState:
        async with self._lock:
            prev_state = self._state
            self._cancel_timer_locked()
            self._query_gen += 1
            self._state = AssistantState.CAPTURING
            self._show_box = True

            if prev_state == AssistantState.SPEAKING:
                await self._emit_locked(
                    HudStateEvent(
                        type="tts_command",
                        state=self._state,
                        show_box=True,
                        status_text="Listening...",
                        payload={"action": "stop", "text": "", "use_native_tts": True},
                    )
                )

            await self._emit_locked(
                HudStateEvent(
                    type="state_update",
                    state=self._state,
                    show_box=True,
                    status_text="Listening...",
                )
            )
            return self._state

    async def on_query_submitted(self) -> AssistantState:
        async with self._lock:
            self._cancel_timer_locked()
            self._query_gen += 1
            self._state = AssistantState.THINKING
            self._show_box = True
            await self._emit_locked(
                HudStateEvent(
                    type="state_update",
                    state=self._state,
                    show_box=True,
                    status_text="Thinking...",
                )
            )
            return self._state

    async def on_response_ready(
        self,
        has_tts: bool = True,
        expected_query_gen: int | None = None,
    ) -> AssistantState:
        async with self._lock:
            if self._state != AssistantState.THINKING:
                return self._state
            if expected_query_gen is not None and expected_query_gen != self._query_gen:
                return self._state
            self._cancel_timer_locked()
            if has_tts:
                self._state = AssistantState.SPEAKING
                self._show_box = True
                await self._emit_locked(
                    HudStateEvent(
                        type="state_update",
                        state=self._state,
                        show_box=True,
                        status_text="Speaking...",
                    )
                )
            else:
                self._enter_followup_locked()
                await self._emit_locked(
                    HudStateEvent(
                        type="state_update",
                        state=self._state,
                        show_box=True,
                        remaining_sec=self._active_listen_sec,
                        total_sec=self._active_listen_sec,
                        status_text="Listening for follow-up...",
                    )
                )
            return self._state

    async def on_tts_finished(self) -> AssistantState:
        async with self._lock:
            if self._state != AssistantState.SPEAKING:
                return self._state

            self._enter_followup_locked()
            await self._emit_locked(
                HudStateEvent(
                    type="state_update",
                    state=self._state,
                    show_box=True,
                    remaining_sec=self._active_listen_sec,
                    total_sec=self._active_listen_sec,
                    status_text="Listening for follow-up...",
                )
            )
            return self._state

    async def on_error(
        self,
        message: str = "",
        return_to_sleep: bool = False,
        expected_query_gen: int | None = None,
    ) -> AssistantState:
        async with self._lock:
            if expected_query_gen is not None and expected_query_gen != self._query_gen:
                return self._state
            if self._state == AssistantState.SLEEPING and not return_to_sleep:
                return self._state
            self._cancel_timer_locked()
            if return_to_sleep:
                self._query_gen += 1
                self._state = AssistantState.SLEEPING
                self._show_box = False
                await self._emit_locked(
                    HudStateEvent(
                        type="error",
                        state=self._state,
                        show_box=False,
                        status_text=message or "Returning to sleep.",
                        payload={"error": message},
                    )
                )
            else:
                self._enter_followup_locked()
                await self._emit_locked(
                    HudStateEvent(
                        type="error",
                        state=self._state,
                        show_box=True,
                        remaining_sec=self._active_listen_sec,
                        total_sec=self._active_listen_sec,
                        status_text="Issue encountered",
                        payload={"error": message},
                    )
                )
            return self._state

    async def on_local_command(self, cmd: LocalCommand) -> AssistantState:
        if cmd == LocalCommand.WAKE:
            return await self.on_tap_or_wake()

        async with self._lock:
            prev_state = self._state
            if cmd in {LocalCommand.SLEEP, LocalCommand.CLOSE_BOX, LocalCommand.CANCEL}:
                self._cancel_timer_locked()
                self._query_gen += 1
                self._state = AssistantState.SLEEPING
                self._show_box = False

                if prev_state == AssistantState.SPEAKING:
                    await self._emit_locked(
                        HudStateEvent(
                            type="tts_command",
                            state=self._state,
                            show_box=False,
                            status_text="",
                            payload={"action": "stop", "text": "", "use_native_tts": True},
                        )
                    )

                await self._emit_locked(
                    HudStateEvent(
                        type="state_update",
                        state=self._state,
                        show_box=False,
                        status_text="",
                    )
                )
                return self._state

            if cmd == LocalCommand.STOP_SPEAKING:
                if prev_state == AssistantState.SPEAKING:
                    self._enter_followup_locked()
                    await self._emit_locked(
                        HudStateEvent(
                            type="tts_command",
                            state=self._state,
                            show_box=True,
                            remaining_sec=self._active_listen_sec,
                            total_sec=self._active_listen_sec,
                            status_text="Speech stopped",
                            payload={"action": "stop", "text": "", "use_native_tts": True},
                        )
                    )
                    await self._emit_locked(
                        HudStateEvent(
                            type="state_update",
                            state=self._state,
                            show_box=True,
                            remaining_sec=self._active_listen_sec,
                            total_sec=self._active_listen_sec,
                            status_text="Listening for follow-up...",
                        )
                    )
                else:
                    await self._emit_locked(
                        HudStateEvent(
                            type="tts_command",
                            state=self._state,
                            show_box=self._show_box,
                            remaining_sec=self.remaining_sec,
                            total_sec=self._active_listen_sec if self._state == AssistantState.FOLLOWUP else 0.0,
                            status_text="",
                            payload={"action": "stop", "text": "", "use_native_tts": True},
                        )
                    )
                return self._state

            return self._state

    async def on_ui_command(
        self,
        action: str,
        payload: dict[str, object] | None = None,
        status_text: str = "",
        show_box: bool | None = None,
    ) -> AssistantState:
        async with self._lock:
            target_show = self._show_box if show_box is None else bool(show_box)
            self._show_box = target_show
            merged_payload = dict(payload or {})
            merged_payload["action"] = action
            await self._emit_locked(
                HudStateEvent(
                    type="ui_action",
                    state=self._state,
                    show_box=target_show,
                    remaining_sec=self.remaining_sec,
                    total_sec=(
                        self._active_listen_sec if self._state == AssistantState.FOLLOWUP else 0.0
                    ),
                    status_text=status_text,
                    payload=merged_payload,
                )
            )
            return self._state

    async def shutdown(self) -> None:
        task_to_await: asyncio.Task[None] | None = None
        async with self._lock:
            task_to_await = self._timer_task
            self._cancel_timer_locked()

        if task_to_await is not None and not task_to_await.done():
            try:
                await task_to_await
            except asyncio.CancelledError:
                pass

    def _enter_followup_locked(self) -> None:
        self._cancel_timer_locked()
        self._state = AssistantState.FOLLOWUP
        self._show_box = True
        loop = asyncio.get_running_loop()
        self._followup_deadline = loop.time() + self._active_listen_sec
        self._timer_gen += 1
        gen = self._timer_gen
        self._timer_task = loop.create_task(self._sleep_after_timeout(gen))

    def _cancel_timer_locked(self) -> None:
        self._timer_gen += 1
        self._followup_deadline = None
        if self._timer_task is not None and not self._timer_task.done():
            self._timer_task.cancel()
        self._timer_task = None

    async def _sleep_after_timeout(self, expected_gen: int) -> None:
        try:
            await asyncio.sleep(self._active_listen_sec)
        except asyncio.CancelledError:
            return

        async with self._lock:
            if expected_gen != self._timer_gen:
                return
            if self._state != AssistantState.FOLLOWUP:
                return
            self._followup_deadline = None
            self._timer_task = None
            self._state = AssistantState.SLEEPING
            self._show_box = False
            await self._emit_locked(
                HudStateEvent(
                    type="state_update",
                    state=self._state,
                    show_box=False,
                    remaining_sec=0.0,
                    total_sec=0.0,
                    status_text="",
                )
            )

    async def _emit_locked(self, event: HudStateEvent) -> None:
        if self._on_state_change is None:
            return
        result = self._on_state_change(event)
        if inspect.isawaitable(result):
            await result
