/*
 * Copyright 2021 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package workers

import com.typesafe.config.Config

import javax.inject.Inject
import play.api.{ConfigLoader, Configuration}

import java.util.concurrent.TimeUnit
import scala.concurrent.duration.{DurationConversions, DurationLong, FiniteDuration, NANOSECONDS, TimeUnit}

class WorkerConfig @Inject()(config: Configuration) {

  val addJsonToMessagesWorkerSettings: WorkerSettings =
    WorkerSettings(
      enabled = config.get[Boolean]("workers.add-json-to-messages.enabled"),
      interval = config.get[FiniteDuration]("workers.add-json-to-messages.interval"),
      groupSize = config.get[Int]("workers.add-json-to-messages.group-size"),
      parallelism = config.get[Int]("workers.add-json-to-messages.parallelism"),
      elements = config.get[Int]("workers.add-json-to-messages.throttle.elements"),
      per = config.get[FiniteDuration]("workers.add-json-to-messages.throttle.per")
    )
}

case class WorkerSettings(
  enabled: Boolean,
  interval: FiniteDuration,
  groupSize: Int,
  parallelism: Int,
  elements: Int,
  per: FiniteDuration
)

trait JobConfig {
  val enabled: Boolean
}

object JobConfig {
  implicit val reader: ConfigLoader[JobConfig] = (config: Config, path: String) => {
    ConfigLoader.optionLoader[ScheduledJobConfig]
      .load(config, path)
      .orElse(
        ConfigLoader.optionLoader[StartUpJobConfig]
        .load(config, path)
      ).getOrElse(throw new IllegalStateException("Could not parse config into Scheduled or Start up Job"))
  }
}

case class ScheduledJobConfig(
                               enabled: Boolean,
                               interval: FiniteDuration,
                               groupSize: Int,
                               parallelism: Int,
                               elements: Int,
                               per: FiniteDuration
                             ) extends JobConfig {}

object ScheduledJobConfig {
  implicit val reader: ConfigLoader[ScheduledJobConfig] = (config: Config, path: String) => ScheduledJobConfig(
    enabled = config.getBoolean("enabled"),
    interval = FiniteDuration(config.getDuration("interval").toNanos, TimeUnit.NANOSECONDS),
    groupSize = config.getInt("group-size"),
    parallelism = config.getInt("parallelism"),
    elements = config.getInt("throttle.elements"),
    per = FiniteDuration(config.getDuration("throttle.per").toNanos, TimeUnit.NANOSECONDS)
  )
}

case class StartUpJobConfig(
                           enabled: Boolean
                           ) extends JobConfig

object StartUpJobConfig {
  implicit val reader: ConfigLoader[StartUpJobConfig] = (config: Config, path: String) => StartUpJobConfig(
    enabled = config.getBoolean("enabled")
  )
}
