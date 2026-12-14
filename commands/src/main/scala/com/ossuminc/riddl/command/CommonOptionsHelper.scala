/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.command

import com.ossuminc.riddl.language.Messages.*
import com.ossuminc.riddl.language.Messages
import com.ossuminc.riddl.utils.{CommonOptions, pc}
import com.ossuminc.riddl.utils.StringHelpers
import com.ossuminc.riddl.utils.{PlatformContext, RiddlBuildInfo, SysLogger}
import org.ekrich.config.*
import scopt.*

import java.nio.file.Path
import java.time.{Clock, ZoneId}
import java.util.concurrent.TimeUnit
import scala.concurrent.duration.FiniteDuration
import scala.util.control.NonFatal

/** Handle processing of Language module's CommonOptions */
object CommonOptionsHelper:

  private def year: Int = Clock.systemUTC().instant().atZone(ZoneId.systemDefault()).getYear
  private val start: String = RiddlBuildInfo.startYear
  val blurb: String =
    s"""RIDDL Compiler © $start-$year Ossum Inc. All rights reserved."
       |Version: ${RiddlBuildInfo.version}
       |
       |This program parses, validates and translates RIDDL sources to other kinds
       |of documents. RIDDL is a language for system specification based on Domain
       |Drive Design, Reactive Architecture, and distributed system principles.
       |
       |""".stripMargin

  private inline val show_times = "show-times"
  private inline val show_include_times = "show-include-times"
  private inline val dry_run = "dry-run"
  private inline val verbose = "verbose"
  private inline val debug = "debug"
  private inline val quiet = "quiet"
  private inline val no_ansi_messages = "no-ansi-messages"
  private inline val no_msg_ids = "no-msg-ids"
  private inline val show_warnings = "show-warnings"
  private inline val show_missing_warnings = "show-missing-warnings"
  private inline val show_style_warnings = "show-style-warnings"
  private inline val show_usage_warnings = "show-usage-warnings"
  private inline val show_completeness_warnings = "show-completeness-warnings"
  private inline val show_info_messages = "show-info-messages"
  private inline val show_message_ids = "show-message-ids"
  private inline val sort_messages_by_location = "sort-messages-by-location"
  private inline val group_messages_by_kind = "group-messages-by-kind"
  private inline val max_parallel_parsing = "max-parallel-parsing"
  private inline val max_include_wait = "max-include-wait"
  private inline val warnings_are_fatal = "warnings-are-fatal"
  private inline val auto_generate_bast = "auto-generate-bast"
  private inline val provide_tips = "provide-tips"
  private inline val check_figma_drift = "check-figma-drift"
  private inline val show_advisories = "show-advisories"
  private inline val timeout = "timeout"

  lazy val commonOptionsParser: OParser[Unit, CommonOptions] = {
    val builder: OParserBuilder[CommonOptions] = OParser.builder[CommonOptions]

    import builder.*

    OParser.sequence(
      programName("riddlc"),
      head(blurb),
      opt[Unit]('t', name = show_times)
        .optional()
        .action((_, c) => c.copy(showTimes = true))
        .text("Show parsing phase execution times"),
      opt[Unit]('I', name = show_include_times)
        .optional()
        .action((_, c) => c.copy(showIncludeTimes = true))
        .text("Show parsing of included files execution times"),
      opt[Unit]('d', dry_run)
        .optional()
        .action((_, c) => c.copy(dryRun = true))
        .text("go through the motions but don't write any changes"),
      opt[Unit]('v', verbose)
        .optional()
        .action((_, c) => c.copy(verbose = true))
        .text("Provide verbose output detailing actions taken by riddlc"),
      opt[Unit]('D', debug)
        .optional()
        .action((_, c) => c.copy(debug = true))
        .text("Enable debug output. Only useful for riddlc developers"),
      opt[Unit]('q', quiet)
        .optional()
        .action((_, c) => c.copy(quiet = true))
        .text("Do not print out any output, just do the requested command"),
      opt[Unit]('a', no_ansi_messages)
        .optional()
        .action((_, c) => c.copy(noANSIMessages = true))
        .text("Do not print messages with ANSI formatting"),
      // Negative flag because the ids are ON by default: this asks for the PREVIOUS output, which
      // is the thing a caller with an existing golden or scraper actually wants to name.
      opt[Unit](no_msg_ids)
        .optional()
        .action((_, c) => c.copy(showMessageIds = false))
        .text("Do not print the stable rule id beside each message"),
      opt[Boolean]('w', name = show_warnings)
        .optional()
        .action((s, c) =>
          c.copy(
            showWarnings = s,
            showMissingWarnings = s,
            showStyleWarnings = s,
            showUsageWarnings = s
          )
        )
        .text("Suppress all warning messages so only errors are shown"),
      opt[Boolean]('m', name = show_missing_warnings)
        .optional()
        .action((s, c) => c.copy(showMissingWarnings = s))
        .text("Suppress warnings about things that are missing"),
      opt[Boolean]('s', name = show_style_warnings)
        .optional()
        .action((s, c) => c.copy(showStyleWarnings = s))
        .text("Suppress warnings about questionable input style. "),
      opt[Boolean]('u', name = show_usage_warnings)
        .optional()
        .action((s, c) => c.copy(showUsageWarnings = s))
        .text("Suppress warnings about usage of definitions. "),
      opt[Boolean]('c', name = show_completeness_warnings)
        .optional()
        .action((s, c) => c.copy(showCompletenessWarnings = s))
        .text("Suppress warnings about model completeness. "),
      opt[Boolean](name = show_advisories)
        .optional()
        .action((s, c) => c.copy(showAdvisories = s))
        .text(
          "Show advisories: structural facts that question a design choice the model is " +
            "entitled to make. Not warnings; independent of -w. Default true."
        ),
      opt[Boolean]('i', name = show_info_messages)
        .optional()
        .action((s, c) => c.copy(showInfoMessages = s))
        .text("Suppress information output"),
      opt[Boolean]('S', name = sort_messages_by_location)
        .optional()
        .action((_, c) => c.copy(sortMessagesByLocation = true))
        .text(
          "Print all messages sorted by the file name and line number in which they occur."
        ),
      opt[Boolean]('G', name = group_messages_by_kind)
        .optional()
        .action((_, c) => c.copy(groupMessagesByKind = true))
        .text(
          "Print all messages by their severity kind"
        ),
      opt[Int]('x', name = max_parallel_parsing)
        .optional()
        .action((v, c) => c.copy(maxParallelParsing = v))
        .text(
          "Controls the maximum number of include files that will be parsed in parallel"
        ),
      opt[Int](name = max_include_wait)
        .optional()
        .action((v, c) => c.copy(maxIncludeWait = FiniteDuration(v, "seconds")))
        .text("Maximum time that parsing an include file will wait for it to complete"),
      opt[Int](name = timeout)
        .optional()
        .validate(v =>
          if v > 0 then success else failure("--timeout must be a positive number of seconds")
        )
        .action((v, c) => c.copy(commandTimeout = Some(FiniteDuration(v, "seconds"))))
        .text(
          "Seconds a command waits for its work before giving up (default: the command's own, " +
            "10 for validate)"
        ),
      opt[Boolean](warnings_are_fatal)
        .optional()
        .action((_, c) => c.copy(warningsAreFatal = true))
        .text(
          "Makes validation warnings fatal to encourage code perfection"
        ),
      opt[Unit]('B', auto_generate_bast)
        .optional()
        .action((_, c) => c.copy(autoGenerateBAST = true))
        .text(
          "Automatically generate .bast files next to .riddl files after parsing (like Python's .pyc)"
        ),
      opt[Unit]('P', provide_tips)
        .optional()
        .action((_, c) => c.copy(provideTips = true))
        .text(
          "Include a remediation suggestion (tip) with each message that provides one (for AI-assisted fixing)"
        ),
      opt[Unit](check_figma_drift)
        .optional()
        .action((_, c) => c.copy(checkFigmaDrift = true))
        .text(
          "Check 'figma' references against the Figma REST API (needs network and a FIGMA_TOKEN environment variable)"
        )
    )
  }

  def parseCommonOptions(
    args: Array[String]
  )(using io: PlatformContext): (Option[CommonOptions], Array[String]) = {
    val setup: OParserSetup = new DefaultOParserSetup {
      override def showUsageOnError: Option[Boolean] = Option(false)

      override def renderingMode: RenderingMode.TwoColumns.type =
        RenderingMode.TwoColumns
    }

    val dontTerminate: DefaultOEffectSetup = new DefaultOEffectSetup {
      override def displayToOut(msg: String): Unit = { io.log.info(msg) }

      override def displayToErr(msg: String): Unit = { io.log.error(msg) }

      override def reportError(msg: String): Unit = { io.log.error(msg) }

      override def reportWarning(msg: String): Unit = { io.log.warn(msg) }

      // ignore terminate
      override def terminate(exitState: Either[String, Unit]): Unit = ()
    }

    val saneArgs = args.map(_.trim).filter(_.nonEmpty)
    val options = saneArgs.takeWhile(_.startsWith("-"))
    val remainingOptions = saneArgs.dropWhile(_.startsWith("-"))
    val (common, effects1) = OParser.runParser[CommonOptions](
      commonOptionsParser,
      options,
      com.ossuminc.riddl.utils.CommonOptions.default,
      setup
    )
    OParser.runEffects(effects1, dontTerminate)
    common -> remainingOptions
  }

  private def noBool = Option.empty[Boolean]

  private def commonOptionsReader(config: Config): CommonOptions =
    val default = CommonOptions()
    val obj = config.getObject("common").toConfig
    val showTimes =
      if obj.hasPath(show_times) then obj.getBoolean(show_times) else default.showTimes
    val showIncludeTimes =
      if obj.hasPath(show_include_times) then obj.getBoolean(show_include_times)
      else default.showIncludeTimes
    val verboseV = if obj.hasPath(verbose) then obj.getBoolean(verbose) else default.verbose
    val dryRunV = if obj.hasPath(dry_run) then obj.getBoolean(dry_run) else default.dryRun
    val quietV = if obj.hasPath(quiet) then obj.getBoolean(quiet) else default.quiet
    val debugV = if obj.hasPath(debug) then obj.getBoolean(debug) else default.debug
    val noANSIMessages =
      if obj.hasPath(no_ansi_messages) then obj.getBoolean(no_ansi_messages)
      else default.noANSIMessages
    // HOCON spells it positively (`show-message-ids = false`); the CLI spells it negatively
    // (`--no-msg-ids`). Both set the same field -- a config file reads better stating what it wants
    // on, and a command line reads better naming the departure from the default.
    val showMessageIds =
      if obj.hasPath(show_message_ids) then obj.getBoolean(show_message_ids)
      else default.showMessageIds
    val sortMessagesByLocation =
      if obj.hasPath(sort_messages_by_location) then obj.getBoolean(sort_messages_by_location)
      else default.sortMessagesByLocation
    val groupMessagesByKind =
      if obj.hasPath(group_messages_by_kind) then obj.getBoolean(group_messages_by_kind)
      else default.groupMessagesByKind
    val showWarnings =
      if obj.hasPath(show_warnings) then obj.getBoolean(show_warnings) else default.showWarnings
    val showStyleWarnings =
      if obj.hasPath(show_style_warnings) then obj.getBoolean(show_style_warnings)
      else default.showStyleWarnings
    val showMissingWarnings =
      if obj.hasPath(show_missing_warnings) then obj.getBoolean(show_missing_warnings)
      else default.showMissingWarnings
    val showUsageWarnings =
      if obj.hasPath(show_usage_warnings) then obj.getBoolean(show_usage_warnings)
      else default.showUsageWarnings
    val showCompletenessWarnings =
      if obj.hasPath(show_completeness_warnings) then obj.getBoolean(show_completeness_warnings)
      else default.showCompletenessWarnings
    val showTipMessages =
      if obj.hasPath("show-tip-messages") then obj.getBoolean("show-tip-messages")
      else default.showTipMessages
    val showInfoMessages =
      if obj.hasPath(show_info_messages) then obj.getBoolean(show_info_messages)
      else default.showInfoMessages
    val maxParallelParsing =
      if obj.hasPath(max_parallel_parsing) then obj.getInt(max_parallel_parsing)
      else default.maxParallelParsing
    val maxIncludeWait =
      if obj.hasPath(max_include_wait) then
        val duration = obj.getDuration(max_include_wait)
        val seconds = duration.toMillis
        FiniteDuration(seconds, TimeUnit.MILLISECONDS)
      else default.maxIncludeWait
    val warningsAreFatal =
      if obj.hasPath(warnings_are_fatal) then obj.getBoolean(warnings_are_fatal)
      else default.warningsAreFatal
    val autoGenerateBAST =
      if obj.hasPath(auto_generate_bast) then obj.getBoolean(auto_generate_bast)
      else default.autoGenerateBAST
    val provideTips =
      if obj.hasPath(provide_tips) then obj.getBoolean(provide_tips) else default.provideTips
    val checkFigmaDrift =
      if obj.hasPath(check_figma_drift) then obj.getBoolean(check_figma_drift)
      else default.checkFigmaDrift
    val showAdvisories =
      if obj.hasPath(show_advisories) then obj.getBoolean(show_advisories)
      else default.showAdvisories
    val commandTimeout =
      if obj.hasPath(timeout) then
        Some(FiniteDuration(obj.getDuration(timeout).toMillis, TimeUnit.MILLISECONDS))
      else default.commandTimeout

    CommonOptions(
      showTimes,
      showIncludeTimes,
      verboseV,
      dryRunV,
      quietV,
      showWarnings,
      showMissingWarnings,
      showStyleWarnings,
      showUsageWarnings,
      showCompletenessWarnings,
      showTipMessages,
      showInfoMessages,
      debugV,
      sortMessagesByLocation,
      groupMessagesByKind,
      noANSIMessages,
      maxParallelParsing,
      maxIncludeWait,
      warningsAreFatal,
      autoGenerateBAST,
      provideTips,
      showMessageIds,
      checkFigmaDrift,
      showAdvisories,
      commandTimeout
    )
  end commonOptionsReader

  def loadCommonOptions(configFile: Path)(using
    pc: PlatformContext
  ): Either[Messages, CommonOptions] =
    val options: ConfigParseOptions = ConfigParseOptions.defaults
      .setAllowMissing(true)
      .setOriginDescription(configFile.getFileName.toString)
    try {
      val config = ConfigFactory.parseFile(configFile.toFile, options)
      if pc.options.verbose then {
        pc.log.info(s"Read command options from $configFile")
      }
      val opt = commonOptionsReader(config)
      if pc.options.debug then {
        println(StringHelpers.toPrettyString(options, 1, Some("Loaded common options:")))
      }
      Right(opt)
    } catch {
      case NonFatal(xcptn) =>
        Left(
          errors(
            s"Failed to load options from $configFile because:\n" +
              xcptn.getClass.getSimpleName + ": " + xcptn.getMessage
          )
        )
    }
  end loadCommonOptions
end CommonOptionsHelper
