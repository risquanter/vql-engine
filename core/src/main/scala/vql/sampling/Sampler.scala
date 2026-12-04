package vql.sampling

/**
 * Trait for sampling elements from a population.
 *
 * The sole implementation is [[HDRSampler]], which uses Fisher-Yates shuffle powered by HDR
 * counter-based PRNG. No `scala.util.Random` is used anywhere — all randomness comes from HDR per
 * ADR-003.
 *
 * @tparam A
 *   Type of elements being sampled
 */
trait Sampler[A]:
  /**
   * `n` of the population's elements, in the population's order. All of them when `n` is at least
   * its size.
   *
   * The result holds each selected position of the population once, and its elements are in the
   * population's order. The population's order fixes which elements are selected, so the same
   * population in the same order always gives the same sample (ADR-025).
   *
   * @param population
   *   Elements to sample from, in a fixed order
   * @param n
   *   Number of elements to sample
   */
  def sample(population: IndexedSeq[A], n: Int): Vector[A]

  /**
   * Sample elements and apply a predicate, counting successes.
   *
   * @param population
   *   Elements to sample from, in a fixed order
   * @param n
   *   Number of elements to sample
   * @param predicate
   *   Function to test each sampled element
   * @return
   *   (sampled elements, number of successes)
   */
  def sampleWithPredicate(
    population: IndexedSeq[A],
    n: Int,
    predicate: A => Boolean,
  ): (Vector[A], Int) =
    val sampled   = sample(population, n)
    val successes = sampled.count(predicate)
    (sampled, successes)

end Sampler

object Sampler:

  /**
   * Create an HDR-based sampler.
   *
   * Uses Fisher-Yates shuffle with HDR PRNG for reproducibility. This is the primary (and only)
   * sampler factory.
   *
   * @param config
   *   HDR PRNG configuration (4-layer seed hierarchy)
   */
  def apply[A](config: HDRConfig = HDRConfig.default): HDRSampler[A] =
    HDRSampler[A](config)

  /**
   * Sample with automatic sample size calculation.
   *
   * Convenience method that combines SampleSizeCalculator and HDRSampler.
   *
   * @param population
   *   Population to sample from, in a fixed order
   * @param params
   *   Statistical precision parameters (ε, α)
   * @param config
   *   HDR PRNG configuration
   * @return
   *   (sample, sample size)
   */
  def autoSample[A](
    population: IndexedSeq[A],
    params: SamplingParams = SamplingParams(),
    config: HDRConfig = HDRConfig.default,
  ): (Vector[A], Int) =
    val sampleSize = SampleSizeCalculator.calculateSampleSize(
      population.size,
      params,
    )
    val sampler    = HDRSampler[A](config)
    val sample     = sampler.sample(population, sampleSize)
    (sample, sampleSize)

end Sampler
