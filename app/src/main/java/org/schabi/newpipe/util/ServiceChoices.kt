package org.schabi.newpipe.util

import android.app.Activity
import java.util.function.IntConsumer
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.TunnelDialogs
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** Asks which online service to use. PeerTube consists of many servers, so it needs a second question. */
object ServiceChoices {
    /** @param onPicked gets the id of the service, also when only the server is another one */
    @JvmStatic
    fun ask(activity: Activity, onPicked: IntConsumer) {
        val current = ServiceHelper.getSelectedServiceId(activity)
        val choices = ServiceList.all().map { service ->
            val isPeertube = service.serviceId == ServiceList.PeerTube.serviceId
            val name = if (isPeertube) "${service.serviceInfo.name} (${PeertubeHelper.currentInstance.name})" else service.serviceInfo.name
            Choice(name, icon(service.serviceId), service.serviceId == current) {
                val instances = if (isPeertube) PeertubeHelper.getInstanceList(activity) else emptyList()
                if (instances.size > 1) {
                    askInstance(activity, onPicked)
                } else {
                    pick(activity, service.serviceId, onPicked)
                }
            }
        }
        TunnelDialogs.choose(activity, activity.getString(R.string.service_choice_title), null, choices)
    }

    private fun askInstance(activity: Activity, onPicked: IntConsumer) {
        val current = PeertubeHelper.currentInstance.url
        val choices = PeertubeHelper.getInstanceList(activity).map { instance ->
            Choice(instance.name, WindTunnelIcons.Globe, instance.url == current) {
                PeertubeHelper.selectInstance(instance, activity.applicationContext)
                pick(activity, ServiceList.PeerTube.serviceId, onPicked)
            }
        }
        TunnelDialogs.choose(activity, ServiceList.PeerTube.serviceInfo.name, activity.getString(R.string.service_choice_instance), choices)
    }

    private fun pick(activity: Activity, serviceId: Int, onPicked: IntConsumer) {
        ServiceHelper.setSelectedServiceId(activity, serviceId)
        onPicked.accept(serviceId)
    }

    private fun icon(serviceId: Int) = when (serviceId) {
        ServiceList.YouTube.serviceId -> WindTunnelIcons.Film
        ServiceList.SoundCloud.serviceId -> WindTunnelIcons.Sound
        ServiceList.MediaCCC.serviceId -> WindTunnelIcons.People
        ServiceList.PeerTube.serviceId -> WindTunnelIcons.Globe
        ServiceList.Bandcamp.serviceId -> WindTunnelIcons.Music
        else -> WindTunnelIcons.Film
    }
}
