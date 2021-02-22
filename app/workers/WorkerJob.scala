package workers

import play.api.{ConfigLoader, Configuration}

trait WorkerJob[T <: JobConfig] {
  val config: Configuration

  implicit val loader: ConfigLoader[T]

  val jobName: String

  lazy val jobConfig: T = config.get[T](s"worker.$jobName")

  val schedule: Unit = if(jobConfig.enabled){
    jobConfig match {
      case _: StartUpJobConfig | _: ScheduledJobConfig => startJob()
    }
  }

  def startJob(): Unit
}
