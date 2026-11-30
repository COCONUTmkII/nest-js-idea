import { CanActivate, Controller, Injectable } from '@nestjs/common';

@Injectable()
export class <warning descr="Guard is not applied anywhere">RolesGuard</warning> implements CanActivate {
    canActivate(): boolean {
        return true;
    }
}

@Controller()
export class UsersController {
    constructor(private readonly guard: RolesGuard) {}
}
