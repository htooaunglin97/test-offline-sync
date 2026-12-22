import { TestBed } from '@angular/core/testing';
import { HomePage } from './home-page';

describe('HomePage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
    }).compileComponents();
  });

  it('presents the product overview and capabilities', () => {
    const fixture = TestBed.createComponent(HomePage);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('h1')?.textContent).toContain('with or without a connection');
    expect(element.querySelectorAll('.feature-card')).toHaveLength(3);
    expect(element.querySelectorAll('.flow-steps li')).toHaveLength(4);
  });
});
