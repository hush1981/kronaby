package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

class TemporaryDialFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.TEMPORARY_DIAL) :
    ButtonActionFeature(watch, action, setOf(WatchCommand.DEFAULT_COMPLICATIONS))
